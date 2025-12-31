package com.autoai.sentrymode.core.network.api;

import android.os.Handler;
import android.os.Looper;
import com.autoai.sentrymode.core.network.config.NetworkConfig;
import com.autoai.sentrymode.utils.Logger;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * HTTP 客户端基类
 * ICC 合规: 不依赖第三方库,使用标准 HttpURLConnection
 */
public class HttpClient {
    private static final String TAG = "HttpClient";

    private final ExecutorService executor;
    private final Handler mainHandler;
    private final NetworkConfig config;

    public HttpClient() {
        this.executor = Executors.newFixedThreadPool(4);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.config = NetworkConfig.getInstance();
    }

    /**
     * 异步 POST 请求
     */
    public void postAsync(String endpoint, JSONObject body, ResponseCallback callback) {
        executor.execute(() -> {
            try {
                String response = post(endpoint, body);
                mainHandler.post(() -> callback.onSuccess(response));
            } catch (Exception e) {
                Logger.e(TAG, "POST request failed: " + e.getMessage());
                mainHandler.post(() -> callback.onFailure(e.getMessage()));
            }
        });
    }

    /**
     * 同步 POST 请求
     */
    public String post(String endpoint, JSONObject body) throws Exception {
        String urlStr = config.getApiUrl(endpoint);
        Logger.d(TAG, "POST " + urlStr + " body: " + body.toString());

        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();

        try {
            // 设置请求参数
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("appId", NetworkConfig.AUTH_APP_ID);
            conn.setConnectTimeout(NetworkConfig.CONNECT_TIMEOUT);
            conn.setReadTimeout(NetworkConfig.READ_TIMEOUT);
            conn.setDoOutput(true);
            conn.setDoInput(true);

            // 发送请求体
            byte[] bodyBytes = body.toString().getBytes(StandardCharsets.UTF_8);
            conn.setRequestProperty("Content-Length", String.valueOf(bodyBytes.length));

            try (DataOutputStream os = new DataOutputStream(conn.getOutputStream())) {
                os.write(bodyBytes);
                os.flush();
            }

            // 读取响应
            int responseCode = conn.getResponseCode();
            Logger.d(TAG, "Response code: " + responseCode);

            if (responseCode == HttpURLConnection.HTTP_OK) {
                StringBuilder response = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        response.append(line);
                    }
                }
                String result = response.toString();
                Logger.d(TAG, "Response: " + result);
                return result;
            } else {
                throw new Exception("HTTP error code: " + responseCode);
            }
        } finally {
            conn.disconnect();
        }
    }

    /**
     * 响应回调接口
     */
    public interface ResponseCallback {
        void onSuccess(String response);
        void onFailure(String error);
    }

    /**
     * 关闭线程池
     */
    public void shutdown() {
        executor.shutdown();
    }
}