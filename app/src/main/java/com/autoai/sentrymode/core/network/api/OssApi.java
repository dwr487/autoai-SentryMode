package com.autoai.sentrymode.core.network.api;

import com.autoai.sentrymode.core.network.callback.NetworkCallback;
import com.autoai.sentrymode.core.network.config.NetworkConfig;
import com.autoai.sentrymode.core.network.models.OssToken;
import com.autoai.sentrymode.utils.Logger;
import org.json.JSONObject;

/**
 * OSS API
 * ICC 合规: 获取 OSS 上传凭证
 */
public class OssApi {
    private static final String TAG = "OssApi";

    private final HttpClient httpClient;

    public OssApi(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /**
     * 获取 OSS Token
     */
    public void getOssToken(String appId, String policyType,
                           NetworkCallback<OssToken> callback) {
        try {
            JSONObject body = new JSONObject();
            body.put("appId", appId);
            body.put("policyType", policyType);

            Logger.d(TAG, "getOssToken - appId: " + appId + ", policyType: " + policyType);

            httpClient.postAsync(NetworkConfig.ENDPOINT_OSS_TOKEN, body,
                new HttpClient.ResponseCallback() {
                    @Override
                    public void onSuccess(String response) {
                        try {
                            OssToken token = parseOssToken(response);
                            if (token.isSuccess()) {
                                callback.onSuccess(token);
                            } else {
                                callback.onFailure("Get OSS token failed: " + token.getMsg());
                            }
                        } catch (Exception e) {
                            callback.onFailure("Parse OSS token failed: " + e.getMessage());
                        }
                    }

                    @Override
                    public void onFailure(String error) {
                        callback.onFailure(error);
                    }
                });
        } catch (Exception e) {
            Logger.e(TAG, "getOssToken error: " + e.getMessage());
            callback.onFailure(e.getMessage());
        }
    }

    /**
     * 解析 OSS Token 响应
     */
    private OssToken parseOssToken(String json) throws Exception {
        JSONObject obj = new JSONObject(json);
        OssToken token = new OssToken();
        token.setCode(obj.getInt("code"));
        token.setMsg(obj.optString("msg"));
        token.setDesc(obj.optString("desc"));

        if (obj.has("data")) {
            JSONObject dataObj = obj.getJSONObject("data");
            OssToken.Data data = new OssToken.Data();
            data.setAccessKeyId(dataObj.getString("accessKeyId"));
            data.setAccessKeySecret(dataObj.getString("accessKeySecret"));
            data.setSecurityToken(dataObj.getString("securityToken"));
            data.setExpiration(dataObj.optString("expiration"));
            token.setData(data);
        }

        return token;
    }
}