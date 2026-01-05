package com.autoai.sentrymode.core.video;

import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.core.storage.StorageManager;
import com.autoai.sentrymode.core.vehicle.VinProvider;
import com.autoai.sentrymode.core.vehicle.VinUnavailableException;
import com.autoai.sentrymode.core.video.spec.VideoSpecValidator;
import com.autoai.sentrymode.core.video.spec.ValidationResult;
import com.autoai.sentrymode.core.video.watermark.WatermarkConfig;
import com.autoai.sentrymode.core.video.watermark.WatermarkRenderer;
import com.autoai.sentrymode.utils.Logger;

/**
 * 视频管理器
 * <p>
 * 负责视频录制的全生命周期管理:
 * 1. 相机管理 (CameraController)
 * 2. 录制控制 (VideoEncoder + CircularBuffer + EventRecorder)
 * 3. 存储管理 (StorageManager)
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

    private final Context context;
    private final Handler handler;
    private final CameraController cameraController;
    private final RecordController recordController;
    private final StorageManager storageManager;
    private final VideoSpecValidator specValidator;
    private final VinProvider vinProvider;

    // 状态管理
    private volatile boolean isRecording = false;
    private volatile boolean isWriting = false;
    private volatile boolean isInitialized = false;
    private WatermarkConfig watermarkConfig;
    private WatermarkRenderer watermarkRenderer;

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
     * @param context     上下文
     * @param handler     工作线程 Handler
     * @param vinProvider VIN码提供器
     */
    public VideoManager(Context context, Handler handler, VinProvider vinProvider) {
        this.context = context;
        this.handler = handler;
        this.vinProvider = vinProvider;
        this.cameraController = new CameraController(context, handler);
        this.storageManager = new StorageManager();
        this.recordController = new RecordController(context, handler, storageManager);
        this.specValidator = new VideoSpecValidator();

        try {
            this.initialize();
        }  catch (VinUnavailableException e) {
            // VIN码获取失败 → 禁止哨兵模式开启
            Logger.e(TAG, "VIN码获取失败,VideoManager初始化失败: " + e.getMessage(), e);
        }
        Logger.i(TAG, "VideoManager initialized");
    }

    /**
     * 初始化VideoManager
     * <p>
     * 执行流程:
     * 1. 获取VIN码 (强制要求)
     * 2. 配置水印 (VIN码 + 时间戳)
     * 3. 初始化水印渲染器
     * <p>
     * 异常处理:
     * - VIN码获取失败 → 抛出异常,禁止哨兵模式开启
     *
     * @throws VinUnavailableException VIN码获取失败
     */
    public void initialize() throws VinUnavailableException {
        Logger.i(TAG, "Initialize VideoManager with VIN validation...");

        try {
            // Step 1: 获取VIN码 (强制要求,合规性检查)
            String vin = vinProvider.getVinCode();
            Logger.i(TAG, "VIN码获取成功: " + vin +  ", 长度: " + vin.length());

            // Step 2: 配置水印
            watermarkConfig = new WatermarkConfig.Builder()
                .vin(vin)                                    // 强制设置VIN码
                .showTimestamp(true)                          // 显示时间戳
                .showVin(true)                                // 显示VIN码
                .position(WatermarkConfig.Position.TOP_LEFT)  // 左上角
                .textSize(24)                                 // 字体大小
                .build();

            Logger.i(TAG, "水印配置成功: " + watermarkConfig);

            // Step 3: 初始化水印渲染器
            // 使用标准视频分辨率 (与VideoEncoder保持一致)
            final int VIDEO_WIDTH = 1920;
            final int VIDEO_HEIGHT = 1080;
            watermarkRenderer = new WatermarkRenderer(watermarkConfig, VIDEO_WIDTH, VIDEO_HEIGHT);
            Logger.i(TAG, "WatermarkRenderer created successfully (" + VIDEO_WIDTH + "x" + VIDEO_HEIGHT + ")");

            // TODO: 在录制开始时调用 watermarkRenderer.initialize() (需要OpenGL线程)
            // TODO: 将 watermarkRenderer 集成到视频编码流程

            isInitialized = true;
            Logger.i(TAG, "VideoManager initialization completed");

        } catch (VinUnavailableException e) {
            // VIN码获取失败 → 禁止哨兵模式开启
            Logger.e(TAG, "VIN码获取失败,VideoManager初始化失败: " + e.getMessage(), e);
            throw e;
        } catch (Exception e) {
            // 其他异常 (水印配置异常等)
            Logger.e(TAG, "VideoManager初始化失败: " + e.getMessage(), e);
            throw new VinUnavailableException(
                VinUnavailableException.Type.UNKNOWN,
                "VideoManager初始化失败: " + e.getMessage(),
                e
            );
        }
    }

    /**
     * 开启录制
     * <p>
     * 执行流程:
     * 1. 打开相机
     * 2. 启动循环录制 (VideoEncoder + CircularBuffer)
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
     * 1. 停止循环录制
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
            recordController.stopCircularRecording();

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
     * 2. 否则开始事件录制: 导出CircularBuffer + 启动EventRecorder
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
                Logger.i(TAG, "Already writing, cancel backward delay and continue");
                // 取消后向延迟定时器,继续录制
                recordController.cancelBackwardDelay();
                // TODO: 追加事件信息到 event.json
                return;
            }

            // 开始事件录制
            boolean started = recordController.startEventRecording(eventType, eventLevel);

            if (started) {
                isWriting = true;
                Logger.i(TAG, "Event recording started");
            } else {
                Logger.e(TAG, "Failed to start event recording");
            }
        });
    }

    /**
     * 事件结束 (风险解除)
     * <p>
     * 执行流程:
     * 1. 通知 RecordController 结束事件录制
     * 2. RecordController 会继续录制 15s (后向) 后自动停止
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

            // 结束事件录制 (启动后向 15s 延迟)
            recordController.endEventRecording();

            // 标记将在后向延迟后恢复循环录制
            isWriting = false;

            Logger.i(TAG, "Event recording ending (will stop after 15s backward)");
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

            // 释放水印渲染器
            if (watermarkRenderer != null) {
                // TODO: 在OpenGL线程中调用 watermarkRenderer.release()
                // 当前暂时不调用,避免非OpenGL线程错误
                watermarkRenderer = null;
                Logger.i(TAG, "WatermarkRenderer released");
            }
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

    /**
     * 获取循环缓存统计信息
     *
     * @return 统计字符串
     */
    public String getBufferStats() {
        return recordController.getBufferStats();
    }

    /**
     * 获取存储统计信息
     *
     * @return 统计字符串
     */
    public String getStorageStats() {
        return recordController.getStorageStats();
    }

    /**
     * 获取水印渲染器 (供测试使用)
     *
     * @return 水印渲染器实例,如果未初始化则返回 null
     */
    public WatermarkRenderer getWatermarkRenderer() {
        return watermarkRenderer;
    }

    // ========== 内部方法 ==========

    /**
     * 启动循环录制
     */
    private void startCircularRecording(VideoCallback callback) {
        Logger.i(TAG, "Start circular recording");

        // Step 1: 先启动 VideoEncoder (RecordController)
        boolean started = recordController.startCircularRecording(new RecordController.RecordCallback() {
            @Override
            public void onCircularRecordingStarted() {
                Logger.i(TAG, "VideoEncoder started");

                // Step 2: 获取编码器输入Surface
                android.view.Surface surface = recordController.getInputSurface();
                if (surface == null) {
                    Logger.e(TAG, "VideoEncoder input surface is null");
                    callback.onError("Failed to get encoder input surface");
                    return;
                }

                // Step 3: 校验Surface规格
                Logger.i(TAG, "Validating surface spec...");
                ValidationResult validationResult = specValidator.validate(surface);

                if (!validationResult.isValid()) {
                    // 规格校验失败,禁止录像
                    String errorMsg = "视频规格校验失败: " + validationResult.getErrorMessage();
                    Logger.e(TAG, errorMsg);
                    recordController.stopCircularRecording();
                    callback.onError(errorMsg);
                    // TODO: 上报异常到TSP
                    return;
                }

                // 规格校验通过,记录匹配的规格
                Logger.i(TAG, "Surface spec validation passed: " +
                    validationResult.getMatchedRequirement().getDescription() +
                    " (actual: " + validationResult.getActualSpec() + ")");
                Logger.i(TAG, "Encoder config: " + validationResult.getEncoderConfig());

                // Step 4: 创建 Camera2 捕获会话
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
                        recordController.stopCircularRecording();
                        callback.onError(error);
                    }
                });
            }

            @Override
            public void onCircularRecordingStopped() {
                Logger.i(TAG, "Circular recording stopped");
                cameraController.stopCaptureSession();
                isRecording = false;
            }

            @Override
            public void onEventRecordingStarted(String eventType, int eventLevel) {
                Logger.i(TAG, "Event recording started: " + eventType + " L" + eventLevel);
            }

            @Override
            public void onEventFileGenerated(String filePath) {
                Logger.i(TAG, "Event file generated: " + filePath);
                isWriting = false;  // 事件录制完成,恢复循环录制状态
                callback.onFileGenerated(filePath);
            }

            @Override
            public void onError(String error) {
                Logger.e(TAG, "Recording error: " + error);
                isRecording = false;
                isWriting = false;
                callback.onError(error);
            }
        });

        if (!started) {
            Logger.e(TAG, "Failed to start circular recording");
            callback.onError("Failed to start encoder");
        }
    }
}