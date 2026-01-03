package com.autoai.sentrymode.core.statemachine;

import android.os.Handler;

import com.autoai.sentrymode.core.carsignal.CarSignalManager;
import com.autoai.sentrymode.core.statemachine.events.SystemFaultEvent;
import com.autoai.sentrymode.utils.Logger;

/**
 * 预开启期间条件监控器
 * <p>
 * 职责:
 * 1. 每5秒检查一次开启条件 (SOC/P档/系统故障)
 * 2. 条件不满足时立即触发 SystemFaultEvent
 * 3. 支持监控暂停/恢复
 * <p>
 * 监控条件:
 * - SOC ≥20% (纯电) 或 ≥25% (增程)
 * - 车辆处于P档
 * - 无点火信号 (熄火状态)
 * - 无OTA正在进行
 *
 * @author ICC Team
 * @version 1.0
 */
public class PreArmedConditionMonitor {
    private static final String TAG = "PreArmedConditionMonitor";
    private static final long CHECK_INTERVAL_MS = 5000; // 5秒

    // SOC 阈值
    private static final float SOC_THRESHOLD_PURE_ELECTRIC = 20.0f;  // 纯电: 20%
    private static final float SOC_THRESHOLD_EXTENDED_RANGE = 25.0f; // 增程: 25%

    private final Handler handler;
    private final SentryStateMachine stateMachine;
    private final CarSignalManager carSignalManager;

    private volatile boolean isMonitoring = false;
    private VehicleType vehicleType = VehicleType.PURE_ELECTRIC; // 默认纯电

    /**
     * 车辆类型枚举
     */
    public enum VehicleType {
        PURE_ELECTRIC,    // 纯电
        EXTENDED_RANGE    // 增程
    }

    public PreArmedConditionMonitor(
            Handler handler,
            SentryStateMachine stateMachine,
            CarSignalManager carSignalManager
    ) {
        this.handler = handler;
        this.stateMachine = stateMachine;
        this.carSignalManager = carSignalManager;
    }

    /**
     * 设置车辆类型
     *
     * @param vehicleType 车辆类型
     */
    public void setVehicleType(VehicleType vehicleType) {
        this.vehicleType = vehicleType;
        Logger.i(TAG, "Vehicle type set to: " + vehicleType);
    }

    /**
     * 启动监控
     */
    public void startMonitoring() {
        if (isMonitoring) {
            Logger.w(TAG, "Monitoring already started");
            return;
        }
        isMonitoring = true;
        Logger.i(TAG, "Start condition monitoring (interval=" + CHECK_INTERVAL_MS + "ms)");
        scheduleNextCheck();
    }

    /**
     * 停止监控
     */
    public void stopMonitoring() {
        if (!isMonitoring) {
            return;
        }
        isMonitoring = false;
        handler.removeCallbacks(checkRunnable);
        Logger.i(TAG, "Monitoring stopped");
    }

    /**
     * 是否正在监控
     */
    public boolean isMonitoring() {
        return isMonitoring;
    }

    /**
     * 定期检查任务
     */
    private final Runnable checkRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isMonitoring) {
                return;
            }

            // 执行条件检查
            ConditionCheckResult result = checkConditions();

            if (!result.isValid()) {
                // 条件不满足 → 触发故障事件
                Logger.w(TAG, "Condition check failed: " + result.getFailureReason());
                stateMachine.handleEvent(
                        new SystemFaultEvent(
                                SystemFaultEvent.FaultType.SYSTEM_ERROR,
                                result.getFailureReason()
                        )
                );
                stopMonitoring();
            } else {
                // 条件满足 → 继续下一轮检查
                Logger.d(TAG, "Conditions check passed");
                scheduleNextCheck();
            }
        }
    };

    /**
     * 调度下一次检查
     */
    private void scheduleNextCheck() {
        handler.postDelayed(checkRunnable, CHECK_INTERVAL_MS);
    }

    /**
     * 检查开启条件
     *
     * @return 检查结果
     */
    private ConditionCheckResult checkConditions() {
        // 1. 电量检查
        float soc = carSignalManager.getCurrentSoc();
        float threshold = (vehicleType == VehicleType.PURE_ELECTRIC)
                ? SOC_THRESHOLD_PURE_ELECTRIC
                : SOC_THRESHOLD_EXTENDED_RANGE;

        if (soc < threshold) {
            return ConditionCheckResult.failed(
                    String.format("电量不足: %.1f%% (要求≥%.0f%%)", soc, threshold)
            );
        }

        // 2. P档检查
        if (!carSignalManager.isPGear()) {
            return ConditionCheckResult.failed(
                    "车辆未处于P档 (当前档位: " +
                            com.autoai.sentrymode.core.statemachine.events.GearChangedEvent.gearToString(
                                    carSignalManager.getCurrentGear()) + ")"
            );
        }

        // 3. 点火状态检查 (必须熄火)
        if (carSignalManager.isIgnitionOn()) {
            return ConditionCheckResult.failed("检测到点火信号 (必须熄火状态)");
        }

        // 4. TODO: OTA检查
        // if (otaManager != null && otaManager.isOtaRunning()) {
        //     return ConditionCheckResult.failed("OTA正在进行");
        // }

        // 5. TODO: 系统故障检查
        // if (faultManager != null && faultManager.hasSystemFault()) {
        //     return ConditionCheckResult.failed("检测到系统故障");
        // }

        return ConditionCheckResult.success();
    }

    /**
     * 手动触发一次检查 (用于测试)
     *
     * @return 检查结果
     */
    public ConditionCheckResult checkNow() {
        return checkConditions();
    }
}