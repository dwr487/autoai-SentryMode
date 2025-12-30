package com.autoai.sentrymode.utils;

import android.util.Log;

/**
 * Logger utility for Sentry Mode
 */
public class Logger {
    private static final String TAG_PREFIX = "SentryMode_";
    private static boolean isDebugEnabled = true;

    public static void setDebugEnabled(boolean enabled) {
        isDebugEnabled = enabled;
    }

    public static void d(String tag, String message) {
        if (isDebugEnabled) {
            Log.d(TAG_PREFIX + tag, message);
        }
    }

    public static void d(String tag, String message, Throwable tr) {
        if (isDebugEnabled) {
            Log.d(TAG_PREFIX + tag, message, tr);
        }
    }

    public static void i(String tag, String message) {
        Log.i(TAG_PREFIX + tag, message);
    }

    public static void i(String tag, String message, Throwable tr) {
        Log.i(TAG_PREFIX + tag, message, tr);
    }

    public static void w(String tag, String message) {
        Log.w(TAG_PREFIX + tag, message);
    }

    public static void w(String tag, String message, Throwable tr) {
        Log.w(TAG_PREFIX + tag, message, tr);
    }

    public static void e(String tag, String message) {
        Log.e(TAG_PREFIX + tag, message);
    }

    public static void e(String tag, String message, Throwable tr) {
        Log.e(TAG_PREFIX + tag, message, tr);
    }

    public static void v(String tag, String message) {
        if (isDebugEnabled) {
            Log.v(TAG_PREFIX + tag, message);
        }
    }

    public static void v(String tag, String message, Throwable tr) {
        if (isDebugEnabled) {
            Log.v(TAG_PREFIX + tag, message, tr);
        }
    }
}
