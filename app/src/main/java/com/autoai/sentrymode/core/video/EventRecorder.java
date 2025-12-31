package com.autoai.sentrymode.core.video;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Environment;
import android.os.Handler;

import com.autoai.sentrymode.core.storage.StorageManager;
import com.autoai.sentrymode.utils.Logger;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 事件录制管理器
 * <p>
 * 功能:
 * 1. 事件触发时导出循环缓存 (前向 15s)
 * 2. 继续录制事件期间的视频
 * 3. 事件结束后录制 15s (后向)
 * 4. 生成最终视频文件
 * <p>
 * 文件命名规则:
 * APH/APL + 时间戳 + 方位
 * 例如: APH_20250101_120000_BACK.mp4
 *
 * @author ICC Team
 * @version 1.0
 */
public class EventRecorder {
    private static final String TAG = "EventRecorder";

    // 存储路径
    private static final String ROOT_PATH = Environment.getExternalStorageDirectory() + "/SentryMode";
    private static final String DATE_FORMAT = "yyyyMMdd_HHmmss";

    // 后向录制时长: 15 秒
    private static final long BACKWARD_DURATION_MS = 15 * 1000;

    // 最大事件录制时长: 2 分钟 (标定量)
    private static final long MAX_EVENT_DURATION_MS = 2 * 60 * 1000;

    private final Handler handler;
    private final StorageManager storageManager;

    // 当前事件信息
    private volatile boolean isRecording = false;
    private String currentEventType;  // "APH" or "APL"
    private int currentEventLevel;
    private String currentFilePath;
    private MediaMuxer mediaMuxer;
    private int videoTrackIndex = -1;
    private long recordingStartTime = 0;  // 录制开始时间

    // 后向录制定时器
    private Runnable backwardStopRunnable;

    // 最大时长检查定时器
    private Runnable maxDurationCheckRunnable;

    // 保存当前视频格式和回调 (用于分段重启)
    private MediaFormat currentVideoFormat;
    private EventCallback currentCallback;

    /**
     * 事件回调接口
     */
    public interface EventCallback {
        /**
         * 事件文件生成完成
         *
         * @param filePath 文件路径
         */
        void onEventFileGenerated(String filePath);

        /**
         * 事件录制错误
         *
         * @param error 错误信息
         */
        void onError(String error);
    }

    /**
     * 构造函数
     *
     * @param handler 工作线程 Handler
     * @param storageManager 存储管理器
     */
    public EventRecorder(Handler handler, StorageManager storageManager) {
        this.handler = handler;
        this.storageManager = storageManager;

        Logger.i(TAG, "EventRecorder initialized");
    }

    /**
     * 开始事件录制
     *
     * @param eventType  事件类型 ("APH" 或 "APL")
     * @param eventLevel 事件等级 (1-3)
     * @param cachedFrames 循环缓存帧 (前向 15s)
     * @param videoFormat 视频格式
     * @param callback 事件回调
     */
    public void startEventRecording(String eventType, int eventLevel,
                                     List<VideoFrame> cachedFrames,
                                     MediaFormat videoFormat,
                                     EventCallback callback) {
        Logger.i(TAG, "Start event recording: " + eventType + " level=" + eventLevel +
                ", cached frames=" + cachedFrames.size());

        if (isRecording) {
            Logger.w(TAG, "Already recording event, ignore");
            return;
        }

        this.currentEventType = eventType;
        this.currentEventLevel = eventLevel;
        this.currentCallback = callback;
        this.currentVideoFormat = videoFormat;  // 保存视频格式 (用于分段重启)

        handler.post(() -> {
            try {
                // 1. 检查存储空间
                StorageManager.FileType fileType = eventType.equals("APH") ?
                        StorageManager.FileType.HIGH_RISK :
                        StorageManager.FileType.LOW_RISK;

                long estimatedSize = 50 * 1024 * 1024; // 预估 50MB
                if (!storageManager.checkSpace(fileType, estimatedSize)) {
                    Logger.e(TAG, "Insufficient storage space");
                    if (currentCallback != null) {
                        currentCallback.onError("Insufficient storage");
                    }
                    return;
                }

                // 2. 创建输出文件
                currentFilePath = generateFilePath(eventType, eventLevel);
                File outputFile = new File(currentFilePath);
                File parentDir = outputFile.getParentFile();
                if (parentDir != null && !parentDir.exists()) {
                    parentDir.mkdirs();
                }

                // 3. 初始化 MediaMuxer
                mediaMuxer = new MediaMuxer(currentFilePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                videoTrackIndex = mediaMuxer.addTrack(videoFormat);
                mediaMuxer.start();

                // 4. 写入缓存帧 (前向 15s)
                writeFrames(cachedFrames);

                // 5. 记录录制开始时间
                recordingStartTime = System.currentTimeMillis();

                // 6. 启动最大时长检查定时器 (2分钟)
                startMaxDurationTimer();

                isRecording = true;

                Logger.i(TAG, "Event recording started: " + currentFilePath + " (max duration: 2min)");

            } catch (IOException e) {
                Logger.e(TAG, "Failed to start event recording: " + e.getMessage());
                if (currentCallback != null) {
                    currentCallback.onError("Failed to start: " + e.getMessage());
                }
                releaseMediaMuxer();
            }
        });
    }

    /**
     * 写入实时帧 (事件进行中)
     *
     * @param frame 视频帧
     */
    public void writeFrame(VideoFrame frame) {
        if (!isRecording || mediaMuxer == null) {
            return;
        }

        handler.post(() -> {
            try {
                ByteBuffer buffer = ByteBuffer.wrap(frame.getData());
                MediaCodec.BufferInfo bufferInfo = frame.toBufferInfo();
                mediaMuxer.writeSampleData(videoTrackIndex, buffer, bufferInfo);
            } catch (Exception e) {
                Logger.e(TAG, "Failed to write frame: " + e.getMessage());
            }
        });
    }

    /**
     * 结束事件录制 (启动后向 15s 延迟)
     */
    public void endEventRecording() {
        Logger.i(TAG, "End event recording (start 15s backward delay)");

        if (!isRecording) {
            Logger.w(TAG, "Not recording, ignore");
            return;
        }

        // 启动后向 15s 延迟定时器
        backwardStopRunnable = () -> {
            Logger.i(TAG, "Backward delay completed, stop event recording");
            stopEventRecording();
        };

        handler.postDelayed(backwardStopRunnable, BACKWARD_DURATION_MS);
    }

    /**
     * 立即停止事件录制
     */
    public void stopEventRecording() {
        Logger.i(TAG, "Stop event recording");

        if (!isRecording) {
            return;
        }

        handler.post(() -> {
            // 取消后向延迟定时器
            if (backwardStopRunnable != null) {
                handler.removeCallbacks(backwardStopRunnable);
                backwardStopRunnable = null;
            }

            // 取消最大时长定时器
            cancelMaxDurationTimer();

            // 停止 MediaMuxer
            releaseMediaMuxer();

            isRecording = false;

            // 通知文件生成完成
            if (currentCallback != null) {
                currentCallback.onEventFileGenerated(currentFilePath);
            }

            Logger.i(TAG, "Event file generated: " + currentFilePath);
        });
    }

    /**
     * 是否正在录制
     *
     * @return true=正在录制, false=未录制
     */
    public boolean isRecording() {
        return isRecording;
    }

    // ========== 内部方法 ==========

    /**
     * 写入多个帧
     *
     * @param frames 帧列表
     */
    private void writeFrames(List<VideoFrame> frames) {
        Logger.d(TAG, "Write " + frames.size() + " cached frames");

        for (VideoFrame frame : frames) {
            try {
                ByteBuffer buffer = ByteBuffer.wrap(frame.getData());
                MediaCodec.BufferInfo bufferInfo = frame.toBufferInfo();
                mediaMuxer.writeSampleData(videoTrackIndex, buffer, bufferInfo);
            } catch (Exception e) {
                Logger.e(TAG, "Failed to write cached frame: " + e.getMessage());
                break;
            }
        }
    }

    /**
     * 释放 MediaMuxer
     */
    private void releaseMediaMuxer() {
        if (mediaMuxer != null) {
            try {
                mediaMuxer.stop();
                mediaMuxer.release();
            } catch (Exception e) {
                Logger.e(TAG, "Failed to release MediaMuxer: " + e.getMessage());
            } finally {
                mediaMuxer = null;
                videoTrackIndex = -1;
            }
        }
    }

    /**
     * 生成文件路径
     * <p>
     * 命名规则: APH/APL_YYYYMMDD_HHMMSS_BACK.mp4
     *
     * @param eventType  事件类型
     * @param eventLevel 事件等级
     * @return 文件路径
     */
    private String generateFilePath(String eventType, int eventLevel) {
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.getDefault());
        String timestamp = sdf.format(new Date());

        // 创建事件目录
        String eventDir = ROOT_PATH + "/" + timestamp;
        File dir = new File(eventDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }

        // 文件名: APH_L2_20250101_120000_BACK.mp4
        String fileName = eventType + "_L" + eventLevel + "_" + timestamp + "_BACK.mp4";

        return eventDir + "/" + fileName;
    }

    /**
     * 启动最大时长检查定时器
     * <p>
     * 2分钟定时器,达到时长后自动分段重启录制
     */
    private void startMaxDurationTimer() {
        // 取消之前的定时器
        cancelMaxDurationTimer();

        maxDurationCheckRunnable = () -> {
            long elapsedTime = System.currentTimeMillis() - recordingStartTime;
            Logger.w(TAG, "Max duration reached: " + (elapsedTime / 1000) + "s, restart recording");

            // 自动分段重启录制
            restartEventRecording();
        };

        handler.postDelayed(maxDurationCheckRunnable, MAX_EVENT_DURATION_MS);
        Logger.d(TAG, "Max duration timer started (2min)");
    }

    /**
     * 取消最大时长检查定时器
     */
    private void cancelMaxDurationTimer() {
        if (maxDurationCheckRunnable != null) {
            handler.removeCallbacks(maxDurationCheckRunnable);
            maxDurationCheckRunnable = null;
            Logger.d(TAG, "Max duration timer canceled");
        }
    }

    /**
     * 自动分段重启录制
     * <p>
     * 流程:
     * 1. 停止当前 MediaMuxer 并生成文件
     * 2. 立即开启新文件录制 (无前向缓存)
     * 3. 重新启动2分钟定时器
     */
    private void restartEventRecording() {
        Logger.i(TAG, "Restart event recording (segment)");

        handler.post(() -> {
            if (!isRecording) {
                Logger.w(TAG, "Not recording, cannot restart");
                return;
            }

            // 1. 停止当前 MediaMuxer
            String previousFilePath = currentFilePath;
            releaseMediaMuxer();

            // 2. 通知上一个文件生成完成
            if (currentCallback != null) {
                currentCallback.onEventFileGenerated(previousFilePath);
            }
            Logger.i(TAG, "Segment file generated: " + previousFilePath);

            // 3. 立即开启新文件录制 (无前向缓存,继续实时录制)
            try {
                // 检查存储空间
                StorageManager.FileType fileType = currentEventType.equals("APH") ?
                        StorageManager.FileType.HIGH_RISK :
                        StorageManager.FileType.LOW_RISK;

                long estimatedSize = 50 * 1024 * 1024; // 预估 50MB
                if (!storageManager.checkSpace(fileType, estimatedSize)) {
                    Logger.e(TAG, "Insufficient storage for segment");
                    if (currentCallback != null) {
                        currentCallback.onError("Insufficient storage for segment");
                    }
                    isRecording = false;
                    return;
                }

                // 创建新文件
                currentFilePath = generateFilePath(currentEventType, currentEventLevel);
                File outputFile = new File(currentFilePath);
                File parentDir = outputFile.getParentFile();
                if (parentDir != null && !parentDir.exists()) {
                    parentDir.mkdirs();
                }

                // 初始化新 MediaMuxer
                mediaMuxer = new MediaMuxer(currentFilePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                videoTrackIndex = mediaMuxer.addTrack(currentVideoFormat);
                mediaMuxer.start();

                // 重置录制开始时间
                recordingStartTime = System.currentTimeMillis();

                // 重新启动2分钟定时器
                startMaxDurationTimer();

                Logger.i(TAG, "Segment recording started: " + currentFilePath);

            } catch (IOException e) {
                Logger.e(TAG, "Failed to restart event recording: " + e.getMessage());
                if (currentCallback != null) {
                    currentCallback.onError("Failed to restart: " + e.getMessage());
                }
                isRecording = false;
            }
        });
    }

    /**
     * 取消后向延迟定时器 (用于重复触发事件时)
     */
    public void cancelBackwardDelay() {
        if (backwardStopRunnable != null) {
            handler.removeCallbacks(backwardStopRunnable);
            backwardStopRunnable = null;
            Logger.i(TAG, "Backward delay canceled due to new event");
        }
    }
}