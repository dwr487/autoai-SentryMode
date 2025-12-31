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
import com.autoai.sentrymode.utils.Logger;
import com.google.gson.Gson;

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
     * 完整流程: 获取Token -> (脱敏) -> 上传OSS -> 上报事件
     */
    public void handleHighPriorityEvent(String eventName, String videoPath,
                                       NetworkCallback<EventReport.Response> callback) {
        Logger.d(TAG, "handleHighPriorityEvent: " + eventName + ", video: " + videoPath);

        // 1. 获取 OSS Token
        getOssToken(new NetworkCallback<OssToken>() {
            @Override
            public void onSuccess(OssToken token) {
                // 2. 上传视频 (TODO: 需要集成视频脱敏)
                uploadFile(videoPath, token, new NetworkCallback<String>() {
                    @Override
                    public void onSuccess(String videoUrl) {
                        // 3. 上报事件
                        EventReport.Params params = new EventReport.Params()
                                .setAlarmLevel(2)
                                .setVideoUrl(videoUrl)
                                .setVideoPath(videoPath);
                        reportEvent(eventName, params, System.currentTimeMillis(), callback);
                    }

                    @Override
                    public void onFailure(String error) {
                        callback.onFailure("Upload video failed: " + error);
                    }

                    @Override
                    public void onProgress(int progress) {
                        Logger.d(TAG, "Upload progress: " + progress + "%");
                    }
                });
            }

            @Override
            public void onFailure(String error) {
                callback.onFailure("Get OSS token failed: " + error);
            }
        });
    }

    // ==================== 生命周期管理 ====================

    /**
     * 释放资源
     */
    public void shutdown() {
        Logger.d(TAG, "shutdown");
        httpClient.shutdown();
    }
}