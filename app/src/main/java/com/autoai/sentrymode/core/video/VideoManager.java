package com.autoai.sentrymode.core.video;

import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.utils.Logger;

/**
 * 视频管理器
 * <p>
 * 负责视频录制的全生命周期管理:
 * 1. 相机管理 (CameraController)
 * 2. 录制控制 (循环录制 + 事件录制)
 * 3. 循环缓存 (15s前向缓存)
 * 4. 文件管理 (存储路径、磁盘空间)
 * <p>
 * 复用 legacy RecordManager 逻辑:
 * - startRecord(): 开启循环录制
 * - stopRecord(): 停止录制
 * - eventStart(): 开始事件录制 (前向15s + 实时录制)
 * - eventEnd(): 结束事件录制 (后向15s延迟)
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoManager {
    private static final String TAG = "VideoManager";

    // 录制时长常量 (毫秒)
    private static final long FORWARD_DURATION = 15 * 1000;   // 前向缓存 15s
    private static final long BACKWARD_DURATION = 15 * 1000;  // 后向延迟 15s
    private static final long MAX_EVENT_DURATION = 5 * 60 * 1000; // 单个事件最大 5 分钟

    private final Context context;
    private final Handler handler;
    private final CameraController cameraController;
    private final RecordController recordController;

    // 状态管理
    private volatile boolean isRecording = false;
    private volatile boolean isWriting = false;

    /**
     * 视频回调接口
     */
    public interface VideoCallback {
        /**
         * 录制错误
         *
         * @param error 错误信息
         */
        void onError(String error);

        /**
         * 录制就绪
         */
        void onReady();

        /**
         * 文件生成
         *
         * @param filePath 文件路径
         */
        void onFileGenerated(String filePath);
    }

    /**
     * 构造函数
     *
     * @param context 上下文
     * @param handler 工作线程 Handler
     */
    public VideoManager(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        this.cameraController = new CameraController(context, handler);
        this.recordController = new RecordController(context, handler);

        Logger.i(TAG, "VideoManager initialized");
    }

    /**
     * 开启录制
     * <p>
     * 执行流程:
     * 1. 打开相机
     * 2. 启动循环录制 (持续录制,循环缓存最新 15s)
     * 3. 回调 onReady
     * <p>
     * 对应 legacy: RecordManager.startRecord()
     *
     * @param callback 视频回调
     */
    public void startRecording(VideoCallback callback) {
        Logger.i(TAG, "Start recording");

        handler.post(() -> {
            if (isRecording) {
                Logger.w(TAG, "Already recording, ignore");
                return;
            }

            // Step 1: 打开相机
            boolean cameraOk = cameraController.openCamera(new CameraController.CameraCallback() {
                @Override
                public void onOpened() {
                    Logger.i(TAG, "Camera opened");
                    startCircularRecording(callback);
                }

                @Override
                public void onError(String error) {
                    Logger.e(TAG, "Camera open failed: " + error);
                    callback.onError("Camera error: " + error);
                }
            });

            if (!cameraOk) {
                Logger.e(TAG, "Failed to open camera");
                callback.onError("Failed to open camera");
            }
        });
    }

    /**
     * 停止录制
     * <p>
     * 执行流程:
     * 1. 停止录制
     * 2. 关闭相机
     * <p>
     * 对应 legacy: RecordManager.stopRecord()
     */
    public void stopRecording() {
        Logger.i(TAG, "Stop recording");

        handler.post(() -> {
            if (!isRecording) {
                Logger.w(TAG, "Not recording, ignore");
                return;
            }

            // 停止录制
            recordController.stopRecording();

            // 关闭相机
            cameraController.closeCamera();

            isRecording = false;
            isWriting = false;

            Logger.i(TAG, "Recording stopped");
        });
    }

    /**
     * 事件开始 (风险检测触发)
     * <p>
     * 执行流程:
     * 1. 如果已在落盘,跳过 (继续当前录制)
     * 2. 否则开始落盘: 前向15s + 实时录制
     * 3. 启动超时保护 (最大5分钟)
     * <p>
     * 对应 legacy: RecordManager.eventStart()
     *
     * @param eventType  事件类型 (如 "APL", "APH")
     * @param eventLevel 事件等级 (1=低, 2=中, 3=高)
     */
    public void eventStart(String eventType, int eventLevel) {
        Logger.i(TAG, "Event start: type=" + eventType + ", level=" + eventLevel);

        handler.post(() -> {
            if (!isRecording) {
                Logger.w(TAG, "Not recording, ignore event");
                return;
            }

            if (isWriting) {
                Logger.i(TAG, "Already writing, skip new event start");
                // TODO: 追加事件信息到 event.json
                return;
            }

            // 开始落盘
            recordController.startEventRecording(
                    eventType,
                    eventLevel,
                    FORWARD_DURATION,
                    MAX_EVENT_DURATION
            );

            isWriting = true;

            Logger.i(TAG, "Event recording started");
        });
    }

    /**
     * 事件结束 (风险解除)
     * <p>
     * 执行流程:
     * 1. 延迟 15s 后停止落盘 (后向缓存)
     * 2. 恢复循环录制状态
     * <p>
     * 对应 legacy: RecordManager.eventEnd()
     */
    public void eventEnd() {
        Logger.i(TAG, "Event end");

        handler.post(() -> {
            if (!isWriting) {
                Logger.w(TAG, "Not writing, ignore event end");
                return;
            }

            // 延迟 15s 停止落盘
            handler.postDelayed(() -> {
                Logger.i(TAG, "Event recording stopped (after 15s backward)");
                recordController.stopEventRecording();
                isWriting = false;
            }, BACKWARD_DURATION);
        });
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release VideoManager");

        handler.post(() -> {
            stopRecording();
            cameraController.release();
            recordController.release();
        });
    }

    /**
     * 检查录制状态
     *
     * @return true=正在录制, false=未录制
     */
    public boolean isRecording() {
        return isRecording;
    }

    /**
     * 检查落盘状态
     *
     * @return true=正在落盘, false=循环录制
     */
    public boolean isWriting() {
        return isWriting;
    }

    // ========== 内部方法 ==========

    /**
     * 启动循环录制
     */
    private void startCircularRecording(VideoCallback callback) {
        Logger.i(TAG, "Start circular recording");

        // Step 1: 先启动 MediaRecorder
        recordController.startCircularRecording(new RecordController.RecordCallback() {
            @Override
            public void onStarted() {
                Logger.i(TAG, "MediaRecorder started");

                // Step 2: 创建 Camera2 捕获会话
                android.view.Surface surface = recordController.getSurface();
                if (surface == null) {
                    Logger.e(TAG, "MediaRecorder surface is null");
                    callback.onError("Failed to get MediaRecorder surface");
                    return;
                }

                cameraController.createCaptureSession(surface, new CameraController.SessionCallback() {
                    @Override
                    public void onConfigured(android.hardware.camera2.CameraCaptureSession session) {
                        Logger.i(TAG, "Capture session configured");
                        isRecording = true;
                        callback.onReady();
                    }

                    @Override
                    public void onError(String error) {
                        Logger.e(TAG, "Capture session error: " + error);
                        recordController.stopRecording();
                        callback.onError(error);
                    }
                });
            }

            @Override
            public void onStopped() {
                Logger.i(TAG, "Circular recording stopped");
                cameraController.stopCaptureSession();
                isRecording = false;
            }

            @Override
            public void onError(String error) {
                Logger.e(TAG, "Circular recording error: " + error);
                isRecording = false;
                callback.onError(error);
            }

            @Override
            public void onFileGenerated(String filePath) {
                Logger.i(TAG, "File generated: " + filePath);
                callback.onFileGenerated(filePath);
            }
        });
    }
}