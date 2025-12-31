package com.autoai.sentrymode.core.network;

import android.content.Context;
import com.autoai.sentrymode.core.network.api.EventApi;
import com.autoai.sentrymode.core.network.api.HttpClient;
import com.autoai.sentrymode.core.network.api.OssApi;
import com.autoai.sentrymode.core.network.callback.NetworkCallback;
import com.autoai.sentrymode.core.network.config.NetworkConfig;
import com.autoai.sentrymode.core.network.models.EventReport;
import com.autoai.sentrymode.core.network.models.OssToken;
import com.autoai.sentrymode.core.network.oss.OssUploader;
import com.autoai.sentrymode.core.video.desensitization.IFrameDesensitizer;
import com.autoai.sentrymode.core.video.desensitization.VideoDesensitizer;
import com.autoai.sentrymode.utils.Logger;
import com.google.gson.Gson;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 云端适配器 - 网络模块统一门面
 *
 * ICC 架构设计:
 * - 统一云端服务接口 (事件上报、OSS上传)
 * - 封装网络实现细节
 * - 支持环境切换 (DEV/PRE/PROD)
 * - 线程安全、异步回调
 *
 * 从 legacy NetWorkHelper 优化升级:
 * - 模块化设计 (EventApi/OssApi)
 * - 标准化接口 (NetworkCallback)
 * - 可测试性增强 (依赖注入)
 */
public class CloudAdapter {
    private static final String TAG = "CloudAdapter";

    private final Context context;
    private final HttpClient httpClient;
    private final EventApi eventApi;
    private final OssApi ossApi;
    private final OssUploader ossUploader;
    private final Gson gson;
    private final ExecutorService desensitizeExecutor;

    // 视频脱敏器 (需要外部设置第三方SDK实现)
    private IFrameDesensitizer frameDesensitizer;

    private static class Holder {
        static CloudAdapter instance;
    }

    private CloudAdapter(Context context) {
        this.context = context.getApplicationContext();
        this.httpClient = new HttpClient();
        this.eventApi = new EventApi(httpClient);
        this.ossApi = new OssApi(httpClient);
        this.ossUploader = new OssUploader(context);
        this.gson = new Gson();
        this.desensitizeExecutor = Executors.newSingleThreadExecutor();
        this.frameDesensitizer = null; // 默认未设置,需要外部注入

        Logger.d(TAG, "CloudAdapter initialized - Environment: "
                + NetworkConfig.getInstance().getEnvironment());
    }

    /**
     * 初始化 (Application.onCreate 中调用)
     */
    public static void init(Context context) {
        if (Holder.instance == null) {
            synchronized (CloudAdapter.class) {
                if (Holder.instance == null) {
                    Holder.instance = new CloudAdapter(context);
                }
            }
        }
    }

    /**
     * 获取实例
     */
    public static CloudAdapter getInstance() {
        if (Holder.instance == null) {
            throw new IllegalStateException("CloudAdapter not initialized. Call init() first.");
        }
        return Holder.instance;
    }

    /**
     * 设置帧脱敏器 (注入第三方SDK实现)
     *
     * @param desensitizer 脱敏器实现
     */
    public void setFrameDesensitizer(IFrameDesensitizer desensitizer) {
        this.frameDesensitizer = desensitizer;
        Logger.i(TAG, "Frame desensitizer set: " +
                (desensitizer != null ? desensitizer.getClass().getSimpleName() : "null"));
    }

    // ==================== 事件上报 ====================

    /**
     * 上报事件
     */
    public void reportEvent(String eventName, EventReport.Params params, long timestamp,
                           NetworkCallback<EventReport.Response> callback) {
        String paramsJson = gson.toJson(params);
        eventApi.reportEvent(eventName, paramsJson, timestamp, callback);
    }

    /**
     * 上报磁盘已满
     */
    public void reportDiskFull(NetworkCallback<EventReport.Response> callback) {
        Logger.d(TAG, "reportDiskFull");
        eventApi.reportDiskFull(callback);
    }

    /**
     * 上报低优先级事件 (仅上报,无视频)
     */
    public void reportLowPriorityEvent(String eventName, int alarmLevel,
                                      NetworkCallback<EventReport.Response> callback) {
        EventReport.Params params = new EventReport.Params().setAlarmLevel(alarmLevel);
        reportEvent(eventName, params, System.currentTimeMillis(), callback);
    }

    // ==================== OSS 上传 ====================

    /**
     * 获取 OSS Token
     */
    public void getOssToken(NetworkCallback<OssToken> callback) {
        ossApi.getOssToken(
                NetworkConfig.OSS_APP_ID,
                NetworkConfig.OSS_POLICY_TYPE,
                callback
        );
    }

    /**
     * 上传文件到 OSS
     */
    public void uploadFile(String filePath, OssToken ossToken,
                          NetworkCallback<String> callback) {
        ossUploader.uploadFile(filePath, ossToken, callback);
    }

    /**
     * 上传文件并删除本地文件
     */
    public void uploadAndDeleteFile(String filePath, OssToken ossToken,
                                   NetworkCallback<String> callback) {
        ossUploader.uploadAndDelete(filePath, ossToken, callback);
    }

    /**
     * 处理高优先级事件 (上传视频 + 上报)
     * <p>
     * 完整流程: 获取Token -> 视频脱敏 -> 上传OSS -> 上报事件
     *
     * @param eventName  事件名称
     * @param videoPath  原始视频路径
     * @param callback   回调
     */
    public void handleHighPriorityEvent(String eventName, String videoPath,
                                       NetworkCallback<EventReport.Response> callback) {
        Logger.d(TAG, "handleHighPriorityEvent: " + eventName + ", video: " + videoPath);

        // 1. 获取 OSS Token
        getOssToken(new NetworkCallback<OssToken>() {
            @Override
            public void onSuccess(OssToken token) {
                // 2. 视频脱敏处理
                desensitizeAndUpload(eventName, videoPath, token, callback);
            }

            @Override
            public void onFailure(String error) {
                callback.onFailure("Get OSS token failed: " + error);
            }
        });
    }

    /**
     * 视频脱敏并上传
     * <p>
     * 如果已设置frameDesensitizer则进行脱敏,否则直接上传原视频
     */
    private void desensitizeAndUpload(String eventName, String videoPath,
                                       OssToken token,
                                       NetworkCallback<EventReport.Response> callback) {
        // 检查是否需要脱敏
        if (frameDesensitizer == null) {
            Logger.w(TAG, "Frame desensitizer not set, upload original video");
            uploadAndReport(eventName, videoPath, videoPath, token, callback, false);
            return;
        }

        // 在后台线程执行脱敏
        desensitizeExecutor.execute(() -> {
            String desensitizedPath = null;
            try {
                // 生成脱敏后的文件路径
                File originalFile = new File(videoPath);
                String fileName = originalFile.getName();
                String desensitizedFileName = fileName.replace(".mp4", "_desensitized.mp4");
                desensitizedPath = new File(originalFile.getParent(), desensitizedFileName)
                        .getAbsolutePath();

                Logger.i(TAG, "Start video desensitization: " + videoPath + " -> " + desensitizedPath);

                // 创建VideoDesensitizer并处理
                VideoDesensitizer videoDesensitizer = new VideoDesensitizer(context, frameDesensitizer);

                final String finalDesensitizedPath = desensitizedPath;
                videoDesensitizer.processVideo(videoPath, desensitizedPath,
                        new VideoDesensitizer.ProgressCallback() {
                            @Override
                            public void onProgress(float progress) {
                                Logger.d(TAG, "Desensitization progress: " + (int) (progress * 100) + "%");
                            }

                            @Override
                            public void onComplete(String outputPath) {
                                Logger.i(TAG, "Desensitization complete: " + outputPath);
                                // 上传脱敏后的视频
                                uploadAndReport(eventName, videoPath, outputPath, token, callback, true);
                            }

                            @Override
                            public void onError(String error) {
                                Logger.e(TAG, "Desensitization failed: " + error);
                                // 脱敏失败,回退到上传原视频
                                Logger.w(TAG, "Fallback to upload original video");
                                uploadAndReport(eventName, videoPath, videoPath, token, callback, false);
                            }
                        });

            } catch (Exception e) {
                Logger.e(TAG, "Desensitization exception: " + e.getMessage(), e);
                // 异常处理,回退到上传原视频
                uploadAndReport(eventName, videoPath, videoPath, token, callback, false);

                // 清理失败的脱敏文件
                if (desensitizedPath != null) {
                    new File(desensitizedPath).delete();
                }
            }
        });
    }

    /**
     * 上传视频并上报事件
     *
     * @param eventName        事件名称
     * @param originalPath     原始视频路径
     * @param uploadPath       待上传视频路径 (脱敏后或原始)
     * @param token            OSS Token
     * @param callback         回调
     * @param deleteAfterUpload 上传后是否删除脱敏文件
     */
    private void uploadAndReport(String eventName, String originalPath, String uploadPath,
                                  OssToken token,
                                  NetworkCallback<EventReport.Response> callback,
                                  boolean deleteAfterUpload) {
        NetworkCallback<String> uploadCallback = new NetworkCallback<String>() {
            @Override
            public void onSuccess(String videoUrl) {
                Logger.i(TAG, "Video uploaded: " + videoUrl);

                // 如果上传的是脱敏文件,上传后删除
                if (deleteAfterUpload && !uploadPath.equals(originalPath)) {
                    File desensitizedFile = new File(uploadPath);
                    if (desensitizedFile.delete()) {
                        Logger.d(TAG, "Deleted desensitized file: " + uploadPath);
                    }
                }

                // 上报事件
                EventReport.Params params = new EventReport.Params()
                        .setAlarmLevel(2)
                        .setVideoUrl(videoUrl)
                        .setVideoPath(originalPath); // 记录原始路径
                reportEvent(eventName, params, System.currentTimeMillis(), callback);
            }

            @Override
            public void onFailure(String error) {
                callback.onFailure("Upload video failed: " + error);

                // 上传失败也清理脱敏文件
                if (deleteAfterUpload && !uploadPath.equals(originalPath)) {
                    new File(uploadPath).delete();
                }
            }

            @Override
            public void onProgress(int progress) {
                Logger.d(TAG, "Upload progress: " + progress + "%");
            }
        };

        uploadFile(uploadPath, token, uploadCallback);
    }

    // ==================== 生命周期管理 ====================

    /**
     * 释放资源
     */
    public void shutdown() {
        Logger.d(TAG, "shutdown");
        httpClient.shutdown();
        desensitizeExecutor.shutdown();

        if (frameDesensitizer != null) {
            frameDesensitizer.release();
            frameDesensitizer = null;
        }
    }
}