package com.autoai.sentrymode;

import android.app.Application;
import com.autoai.sentrymode.core.network.CloudAdapter;
import com.autoai.sentrymode.utils.Logger;

/**
 * Sentry Mode Application
 * ICC Standard Compliant Sentry System
 */
public class SentryApplication extends Application {
    private static final String TAG = "SentryApplication";
    private static SentryApplication instance;

    public static SentryApplication getInstance() {
        return instance;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;

        Logger.i(TAG, "SentryApplication initialized");
        Logger.i(TAG, "Package: " + getPackageName());
        Logger.i(TAG, "ICC Standard Sentry Mode v1.0.0");

        // 初始化云端适配器
        CloudAdapter.init(this);
        Logger.i(TAG, "CloudAdapter initialized");
    }

    @Override
    public void onTerminate() {
        super.onTerminate();

        // 释放网络资源
        try {
            CloudAdapter.getInstance().shutdown();
        } catch (Exception e) {
            Logger.e(TAG, "CloudAdapter shutdown failed: " + e.getMessage());
        }

        Logger.i(TAG, "SentryApplication terminated");
    }
}
