package com.autoai.sentrymode.utils;

import androidx.annotation.NonNull;

/**
 * 系统属性工具类
 * <p>
 * 提供访问Android系统属性的工具方法
 * 使用反射访问隐藏的 android.os.SystemProperties API
 * <p>
 * 注意:
 * - SystemProperties 是Android隐藏API,不保证在所有设备上可用
 * - 访问失败时会返回默认值,不会抛出异常
 * - 建议只在系统级应用中使用
 *
 * @author ICC Team
 * @version 1.0
 */
public class SystemPropertyUtils {
    private static final String TAG = "SystemPropertyUtils";

    /**
     * 获取字符串类型的系统属性
     *
     * @param key          属性键 (例如: "ro.vehicle.model", "persist.vehicle.version.vin")
     * @param defaultValue 默认值 (当属性不存在或访问失败时返回)
     * @return 属性值或默认值
     */
    @NonNull
    public static String get(@NonNull String key, @NonNull String defaultValue) {
        try {
            Class<?> systemPropertiesClass = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method getMethod = systemPropertiesClass.getMethod("get", String.class, String.class);
            String value = (String) getMethod.invoke(null, key, defaultValue);
            return value != null ? value : defaultValue;
        } catch (Exception e) {
            Logger.w(TAG, "Failed to get system property: " + key + ", using default: " + defaultValue);
            return defaultValue;
        }
    }

    /**
     * 获取整数类型的系统属性
     *
     * @param key          属性键
     * @param defaultValue 默认值
     * @return 属性值或默认值
     */
    public static int getInt(@NonNull String key, int defaultValue) {
        try {
            Class<?> systemPropertiesClass = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method getIntMethod = systemPropertiesClass.getMethod("getInt", String.class, int.class);
            Integer value = (Integer) getIntMethod.invoke(null, key, defaultValue);
            return value != null ? value : defaultValue;
        } catch (Exception e) {
            Logger.w(TAG, "Failed to get system property (int): " + key + ", using default: " + defaultValue);
            return defaultValue;
        }
    }

    /**
     * 获取长整型的系统属性
     *
     * @param key          属性键
     * @param defaultValue 默认值
     * @return 属性值或默认值
     */
    public static long getLong(@NonNull String key, long defaultValue) {
        try {
            Class<?> systemPropertiesClass = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method getLongMethod = systemPropertiesClass.getMethod("getLong", String.class, long.class);
            Long value = (Long) getLongMethod.invoke(null, key, defaultValue);
            return value != null ? value : defaultValue;
        } catch (Exception e) {
            Logger.w(TAG, "Failed to get system property (long): " + key + ", using default: " + defaultValue);
            return defaultValue;
        }
    }

    /**
     * 获取布尔类型的系统属性
     *
     * @param key          属性键
     * @param defaultValue 默认值
     * @return 属性值或默认值
     */
    public static boolean getBoolean(@NonNull String key, boolean defaultValue) {
        try {
            Class<?> systemPropertiesClass = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method getBooleanMethod = systemPropertiesClass.getMethod("getBoolean", String.class, boolean.class);
            Boolean value = (Boolean) getBooleanMethod.invoke(null, key, defaultValue);
            return value != null ? value : defaultValue;
        } catch (Exception e) {
            Logger.w(TAG, "Failed to get system property (boolean): " + key + ", using default: " + defaultValue);
            return defaultValue;
        }
    }

    /**
     * 设置系统属性 (需要系统权限)
     *
     * @param key   属性键
     * @param value 属性值
     */
    public static void set(@NonNull String key, @NonNull String value) {
        try {
            Class<?> systemPropertiesClass = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method setMethod = systemPropertiesClass.getMethod("set", String.class, String.class);
            setMethod.invoke(null, key, value);
            Logger.d(TAG, "System property set: " + key + " = " + value);
        } catch (Exception e) {
            Logger.e(TAG, "Failed to set system property: " + key, e);
        }
    }

    /**
     * 常用系统属性键
     */
    public static class Keys {
        /** 车辆型号 */
        public static final String VEHICLE_MODEL = "ro.vehicle.model";

        /** VIN码 */
        public static final String VIN = "persist.vehicle.version.vin";

        /** 环境标识 (DEV/PRE/PROD) */
        public static final String ENVIRONMENT = "persist.dd.release";

        /** Android版本 */
        public static final String ANDROID_VERSION = "ro.build.version.release";

        /** 设备型号 */
        public static final String DEVICE_MODEL = "ro.product.model";

        /** 设备制造商 */
        public static final String DEVICE_MANUFACTURER = "ro.product.manufacturer";
    }
}
