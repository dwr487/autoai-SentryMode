package com.autoai.sentrymode.core.network.config;

/**
 * 网络环境枚举
 * 映射小鹏车机系统属性 persist.dd.release
 */
public enum Environment {
    DEV(1, "https://xmart.deploy-test.xiaopeng.com"),      // 开发环境
    PRE(2, "https://xmart.deploy-test.xiaopeng.com"),      // 预发布环境
    PROD(3, "https://xmart.xiaopeng.com");                 // 生产环境

    private final int code;
    private final String baseUrl;

    Environment(int code, String baseUrl) {
        this.code = code;
        this.baseUrl = baseUrl;
    }

    public int getCode() {
        return code;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    /**
     * 根据系统属性值获取环境
     */
    public static Environment fromCode(int code) {
        for (Environment env : values()) {
            if (env.code == code) {
                return env;
            }
        }
        return PROD; // 默认生产环境
    }
}