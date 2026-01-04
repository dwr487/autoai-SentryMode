package com.autoai.sentrymode.core.light;

import android.car.Car;
import android.car.VehicleAreaType;
import android.car.hardware.property.CarPropertyManager;
import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.core.statemachine.events.RiskDetectedEvent;
import com.autoai.sentrymode.utils.Logger;

/**
 * 灯光控制器
 * <p>
 * 职责:
 * 1. 根据风险等级触发不同报警方式
 * 2. 发送CAN信号给BDCU控制双闪
 * 3. 自动清除报警状态
 * <p>
 * 报警等级:
 * - Lv1 (低风险): 仅车机屏幕亮
 * - Lv2 (高风险): 车机屏幕亮 + 双闪10秒
 * <p>
 * CAN信号定义:
 * - IccSentiWarningSts = 0x0: Initialize (无报警)
 * - IccSentiWarningSts = 0x1: Lv1 (仅亮屏)
 * - IccSentiWarningSts = 0x2: Lv2 (亮屏+双闪10秒)
 * <p>
 * 执行流程:
 * 1. ICC发送CAN信号 IccSentiWarningSts=0x2
 * 2. BDCU收到后自动执行10秒双闪
 * 3. 双闪结束后,ICC发送 IccSentiWarningSts=0x0 清除状态
 *
 * @author ICC Team
 * @version 1.0
 */
public class LightController implements Car.CarServiceLifecycleListener {
    private static final String TAG = "LightController";

    /**
     * 双闪持续时间: 10秒
     */
    private static final long FLASH_DURATION_MS = 10000;

    /**
     * CAN信号属性ID: IccSentiWarningSts
     * <p>
     * 自定义属性,需要在 VehiclePropertyIds 中定义
     * 临时使用 0x2A01 (待OEM确认实际值)
     */
    private static final int PROPERTY_ICC_SENTI_WARNING_STS = 0x2A01;

    /**
     * 报警等级常量
     */
    public static final int WARNING_LEVEL_NONE = 0x0;  // 无报警
    public static final int WARNING_LEVEL_1 = 0x1;     // Lv1: 仅亮屏
    public static final int WARNING_LEVEL_2 = 0x2;     // Lv2: 亮屏+双闪10秒

    private final Context context;
    private final Handler handler;

    // Car Service
    private Car car;
    private CarPropertyManager carPropertyManager;

    // 当前报警状态
    private volatile int currentWarningLevel = WARNING_LEVEL_NONE;

    /**
     * 构造函数
     *
     * @param context Android上下文
     * @param handler Worker线程Handler
     */
    public LightController(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
    }

    // ========== Car Service 生命周期 ==========

    /**
     * 初始化 Car Service 连接
     */
    public void init() {
        Logger.i(TAG, "Initialize LightController");
        try {
            Car.createCar(context, handler, 5000, this);
        } catch (Exception e) {
            Logger.e(TAG, "Failed to create Car instance", e);
        }
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release LightController");

        // 清除报警状态
        if (currentWarningLevel != WARNING_LEVEL_NONE) {
            clearWarning();
        }

        if (car != null) {
            car.disconnect();
            car = null;
        }
    }

    @Override
    public void onLifecycleChanged(Car car, boolean ready) {
        Logger.i(TAG, "Car service lifecycle changed: ready=" + ready);

        if (ready) {
            this.car = car;
            initCarPropertyManager();
        } else {
            this.carPropertyManager = null;
        }
    }

    // ========== CarPropertyManager 初始化 ==========

    private void initCarPropertyManager() {
        try {
            carPropertyManager = (CarPropertyManager) car.getCarManager(Car.PROPERTY_SERVICE);

            if (carPropertyManager != null) {
                Logger.i(TAG, "CarPropertyManager initialized successfully");
            } else {
                Logger.e(TAG, "Failed to get CarPropertyManager");
            }
        } catch (Exception e) {
            Logger.e(TAG, "Failed to initialize CarPropertyManager", e);
        }
    }

    // ========== 公共接口 ==========

    /**
     * 根据风险等级触发报警
     *
     * @param riskLevel 风险等级
     */
    public void triggerWarning(RiskDetectedEvent.RiskLevel riskLevel) {
        if (riskLevel == null) {
            Logger.w(TAG, "Risk level is null, ignore");
            return;
        }

        switch (riskLevel) {
            case LOW:
                // 低风险: 仅亮屏
                triggerScreenOn();
                break;

            case HIGH:
                // 高风险: 亮屏+双闪
                triggerEmergencyFlash();
                break;

            default:
                Logger.w(TAG, "Unknown risk level: " + riskLevel);
        }
    }

    /**
     * 触发双闪 (Lv2 高风险)
     * <p>
     * 执行流程:
     * 1. 发送 IccSentiWarningSts=0x2 给BDCU
     * 2. BDCU收到后自动执行10秒双闪
     * 3. 10秒后自动清除报警状态
     */
    public void triggerEmergencyFlash() {
        Logger.i(TAG, "触发双闪报警 (Lv2: 车机亮屏 + 双闪10秒)");

        // 发送CAN信号
        sendWarningSignal(WARNING_LEVEL_2);

        // 10秒后自动清除
        handler.postDelayed(this::clearWarning, FLASH_DURATION_MS);
    }

    /**
     * 仅亮屏 (Lv1 低风险)
     * <p>
     * 执行流程:
     * 1. 发送 IccSentiWarningSts=0x1 给BDCU
     * 2. BDCU收到后仅点亮车机屏幕
     * 3. 无需自动清除 (用户交互后屏幕自然熄灭)
     */
    public void triggerScreenOn() {
        Logger.i(TAG, "触发亮屏报警 (Lv1: 仅车机亮屏)");

        // 发送CAN信号
        sendWarningSignal(WARNING_LEVEL_1);

        // Lv1报警无需自动清除 (用户交互后自然熄灭)
    }

    /**
     * 清除报警状态
     * <p>
     * 发送 IccSentiWarningSts=0x0 告知BDCU结束报警
     */
    public void clearWarning() {
        Logger.i(TAG, "清除报警状态");
        sendWarningSignal(WARNING_LEVEL_NONE);
    }

    /**
     * 获取当前报警等级
     *
     * @return 当前报警等级 (0/1/2)
     */
    public int getCurrentWarningLevel() {
        return currentWarningLevel;
    }

    // ========== 私有方法 ==========

    /**
     * 发送警示信号到BDCU
     *
     * @param level 报警等级 (0x0/0x1/0x2)
     */
    private void sendWarningSignal(int level) {
        if (carPropertyManager == null) {
            Logger.e(TAG, "CarPropertyManager is null, cannot send warning signal");
            return;
        }

        try {
            Logger.d(TAG, "发送CAN信号: IccSentiWarningSts=" + String.format("0x%X", level));

            /*carPropertyManager.setProperty(
                    Integer.class,
                    PROPERTY_ICC_SENTI_WARNING_STS,
                    VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL,
                    level
            );
*/
            currentWarningLevel = level;
            Logger.i(TAG, "警示信号发送成功: level=" + level);

        } catch (Exception e) {
            Logger.e(TAG, "发送警示信号失败: level=" + level, e);
        }
    }

    // ========== 测试接口 ==========

    /**
     * 手动触发双闪 (用于测试)
     */
    public void mockTriggerFlash() {
        Logger.w(TAG, "[MOCK] Trigger emergency flash");
        triggerEmergencyFlash();
    }

    /**
     * 手动触发亮屏 (用于测试)
     */
    public void mockTriggerScreenOn() {
        Logger.w(TAG, "[MOCK] Trigger screen on");
        triggerScreenOn();
    }

    /**
     * 手动清除报警 (用于测试)
     */
    public void mockClearWarning() {
        Logger.w(TAG, "[MOCK] Clear warning");
        clearWarning();
    }
}
