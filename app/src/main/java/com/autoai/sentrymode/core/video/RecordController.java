package com.autoai.sentrymode.core.video;

import android.content.Context;
import android.media.MediaFormat;
import android.os.Handler;

import com.autoai.sentrymode.core.storage.StorageManager;
import com.autoai.sentrymode.utils.Logger;

/**
 * 录制控制器 - 集成 VideoEncoder + CircularBuffer + EventRecorder
 * <p>
 * 架构:
 * Camera2 → VideoEncoder → CircularBuffer (循环缓存)
 *                        → EventRecorder (事件录制)
 * <p>
 * 工作流程:
 * 1. 循环录制模式: 帧 → CircularBuffer (15s 内存缓存)
 * 2. 事件触发: 导出 CircularBuffer 快照 + 继续录制 + 后向 15s
 * 3. 文件生成: APH/APL_L{level}_{timestamp}_BACK.mp4
 *
 * @author ICC Team
 * @version 1.0
 */
public class RecordController {
    private static final String TAG = "RecordController";

    private final Context context;
    private final Handler handler;
    private final StorageManager storageManager;

    // 核心组件
    private final VideoEncoder videoEncoder;
    private final CircularBuffer circularBuffer;
    private final EventRecorder eventRecorder;

    // 录制状态
    private volatile boolean isRecording = false;
    private volatile boolean isEventRecording = false;
    private MediaFormat currentVideoFormat;

    // 回调
    private RecordCallback recordCallback;

    /**
     * 录制回调接口
     */
    public interface RecordCallback {
        /**
         * 循环录制已开始
         */
        void onCircularRecordingStarted();

        /**
         * 循环录制已停止
         */
        void onCircularRecordingStopped();

        /**
         * 事件录制已开始
         *
         * @param eventType  事件类型
         * @param eventLevel 事件等级
         */
        void onEventRecordingStarted(String eventType, int eventLevel);

        /**
         * 事件文件已生成
         *
         * @param filePath 文件路径
         */
        void onEventFileGenerated(String filePath);

        /**
         * 录制错误
         *
         * @param error 错误信息
         */
        void onError(String error);
    }

    /**
     * 构造函数
     *
     * @param context        上下文
     * @param handler        工作线程 Handler
     * @param storageManager 存储管理器
     */
    public RecordController(Context context, Handler handler, StorageManager storageManager) {
        this.context = context;
        this.handler = handler;
        this.storageManager = storageManager;

        // 初始化核心组件
        this.videoEncoder = new VideoEncoder(handler);
        this.circularBuffer = new CircularBuffer();
        this.eventRecorder = new EventRecorder(handler, storageManager);

        Logger.i(TAG, "RecordController initialized");
    }

    /**
     * 开始循环录制
     * <p>
     * 启动 VideoEncoder,帧数据写入 CircularBuffer
     *
     * @param callback 录制回调
     * @return true=启动成功, false=启动失败
     */
    public boolean startCircularRecording(RecordCallback callback) {
        Logger.i(TAG, "Start circular recording");

        if (isRecording) {
            Logger.w(TAG, "Already recording");
            return false;
        }

        this.recordCallback = callback;

        // 启动编码器
        boolean success = videoEncoder.start(new VideoEncoder.FrameCallback() {
            @Override
            public void onFrameEncoded(VideoFrame frame) {
                // 写入循环缓存
                circularBuffer.addFrame(frame);

                // 如果正在事件录制,同时写入事件文件
                if (isEventRecording) {
                    eventRecorder.writeFrame(frame);
                }
            }

            @Override
            public void onOutputFormatChanged(MediaFormat format) {
                Logger.i(TAG, "Video format: " + format);
                currentVideoFormat = format;
            }

            @Override
            public void onError(String error) {
                Logger.e(TAG, "Encoder error: " + error);
                if (recordCallback != null) {
                    recordCallback.onError("Encoder error: " + error);
                }
            }
        });

        if (success) {
            isRecording = true;

            Logger.i(TAG, "Circular recording started");
            if (callback != null) {
                callback.onCircularRecordingStarted();
            }
        } else {
            Logger.e(TAG, "Failed to start circular recording");
            if (callback != null) {
                callback.onError("Failed to start encoder");
            }
        }

        return success;
    }

    /**
     * 停止循环录制
     */
    public void stopCircularRecording() {
        Logger.i(TAG, "Stop circular recording");

        if (!isRecording) {
            Logger.w(TAG, "Not recording");
            return;
        }

        // 停止编码器
        videoEncoder.stop();

        // 清空循环缓存
        circularBuffer.clear();

        isRecording = false;

        Logger.i(TAG, "Circular recording stopped");
        if (recordCallback != null) {
            recordCallback.onCircularRecordingStopped();
        }
    }

    /**
     * 开始事件录制
     * <p>
     * 流程:
     * 1. 导出 CircularBuffer 快照 (前向 15s)
     * 2. 启动 EventRecorder
     * 3. 继续写入实时帧
     * 4. 事件结束后继续录制 15s (后向)
     *
     * @param eventType  事件类型 ("APH" 或 "APL")
     * @param eventLevel 事件等级 (1-3)
     * @return true=启动成功, false=启动失败
     */
    public boolean startEventRecording(String eventType, int eventLevel) {
        Logger.i(TAG, "Start event recording: type=" + eventType + ", level=" + eventLevel);

        if (!isRecording) {
            Logger.e(TAG, "Not in circular recording mode");
            if (recordCallback != null) {
                recordCallback.onError("Not in circular recording mode");
            }
            return false;
        }

        if (isEventRecording) {
            Logger.w(TAG, "Already in event recording");
            return false;
        }

        if (currentVideoFormat == null) {
            Logger.e(TAG, "Video format not ready");
            if (recordCallback != null) {
                recordCallback.onError("Video format not ready");
            }
            return false;
        }

        // 获取循环缓存快照 (前向 15s)
        handler.post(() -> {
            try {
                // 导出快照
                java.util.List<VideoFrame> cachedFrames = circularBuffer.snapshot();

                Logger.i(TAG, "Snapshot exported: " + cachedFrames.size() + " frames, " +
                        circularBuffer.getStats());

                // 启动事件录制
                eventRecorder.startEventRecording(
                        eventType,
                        eventLevel,
                        cachedFrames,
                        currentVideoFormat,
                        new EventRecorder.EventCallback() {
                            @Override
                            public void onEventFileGenerated(String filePath) {
                                Logger.i(TAG, "Event file generated: " + filePath);
                                isEventRecording = false;

                                if (recordCallback != null) {
                                    recordCallback.onEventFileGenerated(filePath);
                                }
                            }

                            @Override
                            public void onError(String error) {
                                Logger.e(TAG, "Event recording error: " + error);
                                isEventRecording = false;

                                if (recordCallback != null) {
                                    recordCallback.onError("Event recording error: " + error);
                                }
                            }
                        }
                );

                isEventRecording = true;

                Logger.i(TAG, "Event recording started");
                if (recordCallback != null) {
                    recordCallback.onEventRecordingStarted(eventType, eventLevel);
                }

            } catch (Exception e) {
                Logger.e(TAG, "Failed to start event recording: " + e.getMessage());
                if (recordCallback != null) {
                    recordCallback.onError("Failed to start event recording: " + e.getMessage());
                }
            }
        });

        return true;
    }

    /**
     * 结束事件录制 (启动后向 15s 延迟)
     */
    public void endEventRecording() {
        Logger.i(TAG, "End event recording");

        if (!isEventRecording) {
            Logger.w(TAG, "Not in event recording");
            return;
        }

        // 通知 EventRecorder 结束 (启动后向 15s 延迟)
        eventRecorder.endEventRecording();

        Logger.i(TAG, "Event recording ending (backward 15s delay)");
    }

    /**
     * 立即停止事件录制
     */
    public void stopEventRecording() {
        Logger.i(TAG, "Stop event recording immediately");

        if (!isEventRecording) {
            Logger.w(TAG, "Not in event recording");
            return;
        }

        // 立即停止
        eventRecorder.stopEventRecording();

        isEventRecording = false;

        Logger.i(TAG, "Event recording stopped");
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release RecordController");

        stopCircularRecording();

        videoEncoder.release();
        circularBuffer.clear();

        recordCallback = null;
    }

    /**
     * 获取编码器 Input Surface
     *
     * @return Surface
     */
    public android.view.Surface getInputSurface() {
        return videoEncoder.getInputSurface();
    }

    /**
     * 是否正在循环录制
     *
     * @return true=正在录制, false=未录制
     */
    public boolean isRecording() {
        return isRecording;
    }

    /**
     * 是否正在事件录制
     *
     * @return true=正在事件录制, false=未事件录制
     */
    public boolean isEventRecording() {
        return isEventRecording;
    }

    /**
     * 获取循环缓存统计信息
     *
     * @return 统计字符串
     */
    public String getBufferStats() {
        return circularBuffer.getStats();
    }

    /**
     * 获取存储统计信息
     *
     * @return 统计字符串
     */
    public String getStorageStats() {
        return storageManager.getStats();
    }

    /**
     * 取消后向延迟定时器
     * <p>
     * 用于重复触发事件时,取消已启动的后向15秒延迟,继续录制
     */
    public void cancelBackwardDelay() {
        Logger.i(TAG, "Cancel backward delay");
        eventRecorder.cancelBackwardDelay();
    }
}