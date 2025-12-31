package com.autoai.sentrymode.core.video;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.ImageReader;
import android.os.Handler;
import android.view.Surface;

import androidx.annotation.NonNull;

import com.autoai.sentrymode.utils.Logger;

import java.util.Arrays;

/**
 * 相机控制器 - 基于 Android Camera2 API
 * <p>
 * 负责相机的打开/关闭和 Surface 管理:
 * 1. 打开相机 (CameraManager.openCamera)
 * 2. 创建预览会话 (createCaptureSession)
 * 3. 提供 Surface 给录制器
 * <p>
 * 使用标准 Android Camera2 API:
 * - CameraManager: 相机管理
 * - CameraDevice: 相机设备
 * - CameraCaptureSession: 捕获会话
 *
 * @author ICC Team
 * @version 1.0
 */
public class CameraController {
    private static final String TAG = "CameraController";

    // 相机配置
    private static final int IMAGE_WIDTH = 1920;
    private static final int IMAGE_HEIGHT = 1080;
    private static final int MAX_IMAGES = 2;

    private final Context context;
    private final Handler handler;
    private final CameraManager cameraManager;

    // 相机状态
    private volatile CameraDevice cameraDevice;
    private volatile CameraCaptureSession captureSession;
    private ImageReader imageReader;
    private String cameraId;

    private CameraCallback currentCallback;

    /**
     * 相机回调接口
     */
    public interface CameraCallback {
        /**
         * 相机已打开
         */
        void onOpened();

        /**
         * 相机错误
         *
         * @param error 错误信息
         */
        void onError(String error);
    }

    /**
     * 构造函数
     *
     * @param context 上下文
     * @param handler 工作线程 Handler
     */
    public CameraController(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        this.cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);

        Logger.i(TAG, "CameraController initialized");
    }

    /**
     * 打开相机
     * <p>
     * 执行流程:
     * 1. 选择后置相机 (LENS_FACING_BACK)
     * 2. 打开相机设备
     * 3. 创建 ImageReader
     *
     * @param callback 相机回调
     * @return true=请求成功, false=请求失败
     */
    public boolean openCamera(CameraCallback callback) {
        Logger.i(TAG, "Open camera");

        if (cameraDevice != null) {
            Logger.w(TAG, "Camera already open");
            callback.onOpened();
            return true;
        }

        this.currentCallback = callback;

        try {
            // Step 1: 选择后置相机
            cameraId = selectBackCamera();
            if (cameraId == null) {
                Logger.e(TAG, "No back camera found");
                callback.onError("No back camera found");
                return false;
            }

            Logger.i(TAG, "Selected camera: " + cameraId);

            // Step 2: 创建 ImageReader
            imageReader = ImageReader.newInstance(
                    IMAGE_WIDTH,
                    IMAGE_HEIGHT,
                    ImageFormat.YUV_420_888,
                    MAX_IMAGES
            );

            // Step 3: 打开相机
            cameraManager.openCamera(cameraId, stateCallback, handler);

            return true;

        } catch (CameraAccessException e) {
            Logger.e(TAG, "Failed to open camera: " + e.getMessage());
            callback.onError("Camera access exception: " + e.getMessage());
            return false;
        } catch (SecurityException e) {
            Logger.e(TAG, "No camera permission: " + e.getMessage());
            callback.onError("No camera permission");
            return false;
        }
    }

    /**
     * 关闭相机
     */
    public void closeCamera() {
        Logger.i(TAG, "Close camera");

        // 关闭捕获会话
        if (captureSession != null) {
            captureSession.close();
            captureSession = null;
        }

        // 关闭相机设备
        if (cameraDevice != null) {
            cameraDevice.close();
            cameraDevice = null;
        }

        // 关闭 ImageReader
        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }

        currentCallback = null;

        Logger.i(TAG, "Camera closed");
    }

    /**
     * 创建捕获会话 (用于录制)
     *
     * @param surface 录制 Surface (来自 MediaRecorder)
     * @param callback 会话回调
     */
    public void createCaptureSession(Surface surface, SessionCallback callback) {
        Logger.i(TAG, "Create capture session");

        if (cameraDevice == null) {
            Logger.e(TAG, "Camera not open");
            callback.onError("Camera not open");
            return;
        }

        try {
            // 创建捕获会话
            cameraDevice.createCaptureSession(
                    Arrays.asList(surface, imageReader.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(@NonNull CameraCaptureSession session) {
                            Logger.i(TAG, "Capture session configured");
                            captureSession = session;

                            try {
                                // 创建捕获请求
                                CaptureRequest.Builder requestBuilder = cameraDevice.createCaptureRequest(
                                        CameraDevice.TEMPLATE_RECORD
                                );
                                requestBuilder.addTarget(surface);

                                // 开始重复捕获
                                session.setRepeatingRequest(
                                        requestBuilder.build(),
                                        null,
                                        handler
                                );

                                callback.onConfigured(session);

                            } catch (CameraAccessException e) {
                                Logger.e(TAG, "Failed to start capture: " + e.getMessage());
                                callback.onError("Failed to start capture");
                            }
                        }

                        @Override
                        public void onConfigureFailed(@NonNull CameraCaptureSession session) {
                            Logger.e(TAG, "Capture session configure failed");
                            callback.onError("Capture session configure failed");
                        }
                    },
                    handler
            );

        } catch (CameraAccessException e) {
            Logger.e(TAG, "Failed to create capture session: " + e.getMessage());
            callback.onError("Failed to create capture session");
        }
    }

    /**
     * 停止捕获会话
     */
    public void stopCaptureSession() {
        Logger.i(TAG, "Stop capture session");

        if (captureSession != null) {
            try {
                captureSession.stopRepeating();
                captureSession.abortCaptures();
            } catch (CameraAccessException e) {
                Logger.e(TAG, "Failed to stop capture session: " + e.getMessage());
            }
            captureSession.close();
            captureSession = null;
        }
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release CameraController");
        closeCamera();
    }

    /**
     * 获取相机状态
     *
     * @return true=已打开, false=未打开
     */
    public boolean isCameraOpen() {
        return cameraDevice != null;
    }

    /**
     * 获取 ImageReader Surface
     *
     * @return Surface
     */
    public Surface getImageSurface() {
        return imageReader != null ? imageReader.getSurface() : null;
    }

    // ========== 内部方法 ==========

    /**
     * 选择后置相机
     *
     * @return 相机 ID
     */
    private String selectBackCamera() throws CameraAccessException {
        String[] cameraIds = cameraManager.getCameraIdList();

        Logger.d(TAG, "getCameraIdList: " + cameraIds.length);
        for (String id : cameraIds) {
            CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(id);
            Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);

            if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                return id;
            }
        }

        return null;
    }

    /**
     * 相机设备状态回调
     */
    private final CameraDevice.StateCallback stateCallback = new CameraDevice.StateCallback() {
        @Override
        public void onOpened(@NonNull CameraDevice camera) {
            Logger.i(TAG, "Camera opened: " + camera.getId());
            cameraDevice = camera;

            if (currentCallback != null) {
                currentCallback.onOpened();
            }
        }

        @Override
        public void onDisconnected(@NonNull CameraDevice camera) {
            Logger.w(TAG, "Camera disconnected: " + camera.getId());
            camera.close();
            cameraDevice = null;

            if (currentCallback != null) {
                currentCallback.onError("Camera disconnected");
                currentCallback = null;
            }
        }

        @Override
        public void onError(@NonNull CameraDevice camera, int error) {
            Logger.e(TAG, "Camera error: " + error);
            camera.close();
            cameraDevice = null;

            if (currentCallback != null) {
                currentCallback.onError("Camera error: " + error);
                currentCallback = null;
            }
        }
    };

    /**
     * 捕获会话回调接口
     */
    public interface SessionCallback {
        /**
         * 会话已配置
         *
         * @param session 捕获会话
         */
        void onConfigured(CameraCaptureSession session);

        /**
         * 会话错误
         *
         * @param error 错误信息
         */
        void onError(String error);
    }
}