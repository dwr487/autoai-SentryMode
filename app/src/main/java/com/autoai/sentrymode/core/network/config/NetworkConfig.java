package com.autoai.sentrymode.core.network.config;

import com.autoai.sentrymode.utils.Logger;
import java.lang.reflect.Method;

/**
 * 网络配置管理
 * ICC 合规: 支持环境切换、超时配置、重试策略
 */
public class NetworkConfig {
    private static final String TAG = "NetworkConfig";

    // 系统属性
    private static final String PROP_ENVIRONMENT = "persist.dd.release";
    private static final String PROP_VIN = "persist.vehicle.version.vin";

    // API端点
    public static final String ENDPOINT_EVENT_UPLOAD = "/biz/v5/event/vehicleEvent";
    public static final String ENDPOINT_OSS_TOKEN = "/biz/v5/authHub/token";

    // OSS配置
    public static final String OSS_ENDPOINT = "https://oss-cn-hangzhou.aliyuncs.com";
    public static final String OSS_BUCKET_NAME = "bjmarket";
    public static final String OSS_APP_ID = "com.didi.davinci.sentrymode";
    public static final String OSS_POLICY_TYPE = "RW";

    // 认证配置
    public static final String AUTH_APP_ID = "xp_mona_xpdvr";
    public static final String AUTH_SECRET_KEY = "KAqlD15Hq3blskjg";

    // 超时配置 (毫秒)
    public static final int CONNECT_TIMEOUT = 15000;
    public static final int READ_TIMEOUT = 30000;
    public static final int WRITE_TIMEOUT = 30000;

    // 重试配置
    public static final int MAX_RETRY_COUNT = 3;

    // 上传配置
    public static final int UPLOAD_THREAD_COUNT = 10;
    public static final long UPLOAD_PART_SIZE = 20 * 1024 * 1024; // 20MB

    private Environment environment;
    private String vin;

    private static class Holder {
        static final NetworkConfig INSTANCE = new NetworkConfig();
    }

    private NetworkConfig() {
        init();
    }

    public static NetworkConfig getInstance() {
        return Holder.INSTANCE;
    }

    /**
     * 初始化配置
     */
    private void init() {
        int envCode = getSystemPropertyInt(PROP_ENVIRONMENT, Environment.PROD.getCode());
        this.environment = Environment.fromCode(envCode);
        this.vin = getSystemProperty(PROP_VIN, "UNKNOWN_VIN");
        Logger.d(TAG, "NetworkConfig initialized - Environment: " + environment
                + ", VIN: " + vin);
    }

    /**
     * 获取系统属性 (字符串)
     * 使用反射访问隐藏的 SystemProperties API
     */
    private String getSystemProperty(String key, String defaultValue) {
        try {
            Class<?> clazz = Class.forName("android.os.SystemProperties");
            Method method = clazz.getMethod("get", String.class, String.class);
            return (String) method.invoke(null, key, defaultValue);
        } catch (Exception e) {
            Logger.e(TAG, "Failed to get system property: " + key);
            return defaultValue;
        }
    }

    /**
     * 获取系统属性 (整数)
     */
    private int getSystemPropertyInt(String key, int defaultValue) {
        try {
            Class<?> clazz = Class.forName("android.os.SystemProperties");
            Method method = clazz.getMethod("getInt", String.class, int.class);
            return (Integer) method.invoke(null, key, defaultValue);
        } catch (Exception e) {
            Logger.e(TAG, "Failed to get system property: " + key);
            return defaultValue;
        }
    }

    /**
     * 获取当前环境
     */
    public Environment getEnvironment() {
        return environment;
    }

    /**
     * 获取Base URL
     */
    public String getBaseUrl() {
        return environment.getBaseUrl();
    }

    /**
     * 获取完整的API URL
     */
    public String getApiUrl(String endpoint) {
        return getBaseUrl() + endpoint;
    }

    /**
     * 获取车辆VIN码
     */
    public String getVin() {
        return vin;
    }

    /**
     * 设置VIN (用于测试)
     */
    public void setVin(String vin) {
        this.vin = vin;
    }

    /**
     * 生成OSS对象路径
     * 格式: vehicle/{vin}/{localPath}
     */
    public String buildOssObjectPath(String localPath) {
        return "vehicle/" + vin + localPath;
    }

    /**
     * 生成完整的OSS URL
     */
    public String buildOssUrl(String objectPath) {
        return "https://" + OSS_BUCKET_NAME + ".oss-cn-hangzhou.aliyuncs.com/" + objectPath;
    }
}