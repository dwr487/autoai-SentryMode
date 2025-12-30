package com.autoai.sentrymode;

import android.app.Application;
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
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        Logger.i(TAG, "SentryApplication terminated");
    }
}
