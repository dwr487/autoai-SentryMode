package com.autoai.sentrymode.core.network.oss;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.alibaba.sdk.android.oss.ClientException;
import com.alibaba.sdk.android.oss.OSS;
import com.alibaba.sdk.android.oss.OSSClient;
import com.alibaba.sdk.android.oss.ServiceException;
import com.alibaba.sdk.android.oss.callback.OSSCompletedCallback;
import com.alibaba.sdk.android.oss.callback.OSSProgressCallback;
import com.alibaba.sdk.android.oss.common.auth.OSSCredentialProvider;
import com.alibaba.sdk.android.oss.common.auth.OSSStsTokenCredentialProvider;
import com.alibaba.sdk.android.oss.model.CompleteMultipartUploadResult;
import com.alibaba.sdk.android.oss.model.MultipartUploadRequest;
import com.autoai.sentrymode.core.network.callback.NetworkCallback;
import com.autoai.sentrymode.core.network.config.NetworkConfig;
import com.autoai.sentrymode.core.network.models.OssToken;
import com.autoai.sentrymode.utils.Logger;

import java.io.File;

/**
 * OSS 上传管理器
 * ICC 合规: 多线程上传、进度回调、失败重试
 */
public class OssUploader {
    private static final String TAG = "OssUploader";

    private final Context context;
    private final NetworkConfig config;
    private final Handler mainHandler;

    public OssUploader(Context context) {
        this.context = context.getApplicationContext();
        this.config = NetworkConfig.getInstance();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    /**
     * 上传文件到 OSS
     *
     * @param filePath 本地文件路径
     * @param ossToken OSS 凭证
     * @param callback 上传回调
     */
    public void uploadFile(String filePath, OssToken ossToken,
                          NetworkCallback<String> callback) {
        File file = new File(filePath);
        if (!file.exists()) {
            callback.onFailure("File not found: " + filePath);
            return;
        }

        if (!ossToken.isSuccess()) {
            callback.onFailure("Invalid OSS token");
            return;
        }

        try {
            // 创建 OSS 客户端
            OSSCredentialProvider credentialProvider = new OSSStsTokenCredentialProvider(
                    ossToken.getData().getAccessKeyId(),
                    ossToken.getData().getAccessKeySecret(),
                    ossToken.getData().getSecurityToken()
            );

            OSS oss = new OSSClient(context, NetworkConfig.OSS_ENDPOINT, credentialProvider);

            // 构建对象路径
            String objectPath = config.buildOssObjectPath(filePath);
            Logger.d(TAG, "Upload file: " + filePath + " -> " + objectPath);

            // 创建分片上传请求
            MultipartUploadRequest request = new MultipartUploadRequest(
                    NetworkConfig.OSS_BUCKET_NAME,
                    objectPath,
                    filePath
            );

            // 设置上传参数
            request.setPartSize(NetworkConfig.UPLOAD_PART_SIZE);
            request.setThreadNum(NetworkConfig.UPLOAD_THREAD_COUNT);

            // 设置进度回调
            request.setProgressCallback(new OSSProgressCallback<MultipartUploadRequest>() {
                @Override
                public void onProgress(MultipartUploadRequest req, long current, long total) {
                    int progress = (int) (100 * current / total);
                    Logger.d(TAG, "Upload progress: " + progress + "%");
                    mainHandler.post(() -> callback.onProgress(progress));
                }
            });

            // 异步上传
            oss.asyncMultipartUpload(request, new OSSCompletedCallback<MultipartUploadRequest,
                    CompleteMultipartUploadResult>() {
                @Override
                public void onSuccess(MultipartUploadRequest request,
                                     CompleteMultipartUploadResult result) {
                    String ossUrl = config.buildOssUrl(objectPath);
                    Logger.d(TAG, "Upload success: " + ossUrl);
                    mainHandler.post(() -> callback.onSuccess(ossUrl));
                }

                @Override
                public void onFailure(MultipartUploadRequest request,
                                     ClientException clientException,
                                     ServiceException serviceException) {
                    String error = buildErrorMessage(clientException, serviceException);
                    Logger.e(TAG, "Upload failed: " + error);
                    mainHandler.post(() -> callback.onFailure(error));
                }
            });

        } catch (Exception e) {
            Logger.e(TAG, "Upload error: " + e.getMessage());
            callback.onFailure(e.getMessage());
        }
    }

    /**
     * 构建错误信息
     */
    private String buildErrorMessage(ClientException clientException,
                                     ServiceException serviceException) {
        StringBuilder sb = new StringBuilder();
        if (clientException != null) {
            sb.append("Client error: ").append(clientException.getMessage());
        }
        if (serviceException != null) {
            if (sb.length() > 0) sb.append("; ");
            sb.append("Service error: ").append(serviceException.getMessage())
              .append(" (Code: ").append(serviceException.getErrorCode()).append(")");
        }
        return sb.toString();
    }

    /**
     * 上传并删除本地文件
     */
    public void uploadAndDelete(String filePath, OssToken ossToken,
                               NetworkCallback<String> callback) {
        uploadFile(filePath, ossToken, new NetworkCallback<String>() {
            @Override
            public void onSuccess(String ossUrl) {
                // 上传成功后删除本地文件
                File file = new File(filePath);
                if (file.exists() && file.delete()) {
                    Logger.d(TAG, "Deleted local file: " + filePath);
                }
                callback.onSuccess(ossUrl);
            }

            @Override
            public void onFailure(String error) {
                callback.onFailure(error);
            }

            @Override
            public void onProgress(int progress) {
                callback.onProgress(progress);
            }
        });
    }
}