package com.autoai.sentrymode.core.network.api;

import com.autoai.sentrymode.core.network.callback.NetworkCallback;
import com.autoai.sentrymode.core.network.config.NetworkConfig;
import com.autoai.sentrymode.core.network.models.EventReport;
import com.autoai.sentrymode.utils.Logger;
import org.json.JSONObject;

/**
 * 事件上报 API
 * ICC 合规: 事件上报、磁盘满告警
 */
public class EventApi {
    private static final String TAG = "EventApi";

    private final HttpClient httpClient;

    public EventApi(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * 上报事件
     */
    public void reportEvent(String eventName, String params, long timestamp,
                           NetworkCallback<EventReport.Response> callback) {
        try {
            JSONObject body = new JSONObject();
            body.put("event", eventName);
            body.put("params", params);
            body.put("ts", timestamp);

            Logger.d(TAG, "reportEvent: " + eventName);

            httpClient.postAsync(NetworkConfig.ENDPOINT_EVENT_UPLOAD, body,
                new HttpClient.ResponseCallback() {
                    @Override
                    public void onSuccess(String response) {
                        try {
                            JSONObject json = new JSONObject(response);
                            EventReport.Response resp = parseResponse(json);
                            if (resp.isSuccess()) {
                                callback.onSuccess(resp);
                            } else {
                                callback.onFailure("Report failed: " + resp.getMsg());
                            }
                        } catch (Exception e) {
                            callback.onFailure("Parse response failed: " + e.getMessage());
                        }
                    }

                    @Override
                    public void onFailure(String error) {
                        callback.onFailure(error);
                    }
                });
        } catch (Exception e) {
            Logger.e(TAG, "reportEvent error: " + e.getMessage());
            callback.onFailure(e.getMessage());
        }
    }

    /**
     * 上报磁盘已满
     */
    public void reportDiskFull(NetworkCallback<EventReport.Response> callback) {
        String params = new JSONObject().toString();
        reportEvent("disk_full", params, System.currentTimeMillis(), callback);
    }

    /**
     * 解析响应
     */
    private EventReport.Response parseResponse(JSONObject json) throws Exception {
        EventReport.Response response = new EventReport.Response();

        // 标准响应格式: {"code": 200, "data": "...", "msg": "success", "desc": "..."}
        if (json.has("code")) {
            response.setCode(json.getInt("code"));
        }
        if (json.has("data")) {
            response.setData(json.getString("data"));
        }
        if (json.has("msg")) {
            response.setMsg(json.getString("msg"));
        }
        if (json.has("desc")) {
            response.setDesc(json.getString("desc"));
        }

        return response;
    }
}