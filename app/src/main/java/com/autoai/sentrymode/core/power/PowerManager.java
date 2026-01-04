package com.autoai.sentrymode.core.power;

import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.utils.Logger;
import com.autoai.sentrymode.utils.SystemPropertyUtils;

/**
 * 电源管理器
 * <p>
 * 负责高压控制、超时监控和SOC阈值管理:
 * 1. 高压上电/断电 (HvController)
 * 2. 30s 超时监控
 * 3. 错误处理和回调
 * 4. SOC阈值差异化管理 (纯电20%/增程25%)
 * <p>
 * 注意: 整车网络唤醒由独立 T-Box 负责, ICC 不需要管理网络唤醒/休眠
 * <p>
 * 复用 legacy Filter 逻辑:
 * - RHighVoteConFilter → requestHvOn()
 * - RHighVoteDisConFilter → requestHvOff()
 *
 * @author ICC Team
 * @version 1.0
 */
public class PowerManager {
    private static final String TAG = "PowerManager";

    // SOC阈值常量
    private static final int SOC_START_THRESHOLD_PURE_ELECTRIC = 20;  // 纯电开启阈值: 20%
    private static final int SOC_START_THRESHOLD_RANGE_EXTENDER = 25; // 增程开启阈值: 25%
    private static final int SOC_EXIT_THRESHOLD = 15;                 // 统一退出阈值: 15%

    /**
     * 车型类型枚举
     */
    public enum VehicleType {
        PURE_ELECTRIC,   // 纯电
        RANGE_EXTENDER,  // 增程
        HYBRID           // 混动 (暂未支持)
    }

    private final Context context;
    private final Handler handler;
    private final HvController hvController;
    private VehicleType vehicleType = VehicleType.PURE_ELECTRIC; // 默认纯电

    /**
     * 高压回调接口
     */
    public interface HvCallback {
        /**
         * 高压就绪 (30s 内上电成功)
         */
        void onHvReady();

        /**
         * 高压失败 (超时或错误)
         *
         * @param reason 失败原因
         */
        void onHvFailed(String reason);
    }

    /**
     * 构造函数
     *
     * @param context 上下文
     * @param handler 工作线程 Handler
     */
    public PowerManager(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        this.hvController = new HvController(context, handler);

        // 检测车型
        this.vehicleType = detectVehicleType();
        Logger.i(TAG, "PowerManager initialized (vehicleType=" + vehicleType +
                ", T-Box handles network wakeup)");
    }

    /**
     * 检测车型
     * <p>
     * 检测逻辑:
     * 1. 通过 Car Property (INFO_FUEL_TYPE) 检测
     * 2. 通过系统属性 (ro.vehicle.model) 检测
     * 3. 默认返回纯电
     *
     * @return 车型类型
     */
    private VehicleType detectVehicleType() {
        try {
            // TODO: 方法1 - 通过 Car API 检测燃料类型
            // 需要 Car 对象支持,暂时使用方法2

            // 方法2: 通过系统属性检测 (使用反射访问隐藏API)
            String vehicleModel = SystemPropertyUtils.get(SystemPropertyUtils.Keys.VEHICLE_MODEL, "");
            Logger.d(TAG, "Vehicle model from property: " + vehicleModel);

            if (vehicleModel.toUpperCase().contains("EREV") ||
                vehicleModel.toUpperCase().contains("RANGE")) {
                Logger.i(TAG, "Detected RANGE_EXTENDER vehicle");
                return VehicleType.RANGE_EXTENDER;
            } else if (vehicleModel.toUpperCase().contains("EV") ||
                       vehicleModel.toUpperCase().contains("ELECTRIC")) {
                Logger.i(TAG, "Detected PURE_ELECTRIC vehicle");
                return VehicleType.PURE_ELECTRIC;
            }

            // 方法3: 通过配置文件检测 (备用方案)
            // TODO: 从 /system/etc/vehicle_config.xml 读取配置

        } catch (Exception e) {
            Logger.e(TAG, "Vehicle type detection failed, defaulting to PURE_ELECTRIC", e);
        }

        Logger.i(TAG, "Defaulting to PURE_ELECTRIC vehicle");
        return VehicleType.PURE_ELECTRIC;
    }

    /**
     * 请求上高压
     * <p>
     * 执行流程:
     * 1. 请求上高压 (CdpHighVoteReq=CONNECT)
     * 2. 启动 30s 超时监控
     * 3. 等待高压状态变化回调
     * <p>
     * 注意: 网络唤醒由 T-Box 独立负责,不需要 ICC 干预
     *
     * @param callback 高压回调
     */
    public void requestHvOn(HvCallback callback) {
        Logger.i(TAG, "Request HV ON");

        handler.post(() -> {
            // 请求上高压 (带 30s 超时监控)
            hvController.requestConnect(new HvController.HvCallback() {
                @Override
                public void onConnected() {
                    Logger.i(TAG, "HV connected");
                    callback.onHvReady();
                }

                @Override
                public void onTimeout() {
                    Logger.e(TAG, "HV timeout after 30s");
                    callback.onHvFailed("HV timeout after 30s");
                }

                @Override
                public void onError(String error) {
                    Logger.e(TAG, "HV error: " + error);
                    callback.onHvFailed("HV error: " + error);
                }
            });
        });
    }

    /**
     * 请求下高压
     * <p>
     * 执行流程:
     * 1. 取消超时监控
     * 2. 请求断开高压 (CdpHighVoteReq=DISCONNECT)
     * <p>
     * 注意: 网络休眠由 T-Box 独立负责,不需要 ICC 干预
     */
    public void requestHvOff() {
        Logger.i(TAG, "Request HV OFF");

        handler.post(() -> {
            // Step 1: 取消高压监控
            hvController.cancelMonitoring();

            // Step 2: 请求断开高压
            boolean hvOk = hvController.requestDisconnect();
            if (!hvOk) {
                Logger.w(TAG, "HV disconnect request failed (ignore as per legacy logic)");
            }

            Logger.i(TAG, "HV OFF completed");
        });
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release PowerManager");

        handler.post(() -> {
            hvController.release();
        });
    }

    /**
     * 获取当前高压状态
     *
     * @return true=已连接, false=未连接
     */
    public boolean isHvConnected() {
        return hvController.isConnected();
    }

    // ========== SOC阈值管理 ==========

    /**
     * 获取车型类型
     *
     * @return 当前车型
     */
    public VehicleType getVehicleType() {
        return vehicleType;
    }

    /**
     * 设置车型类型 (用于测试或手动配置)
     *
     * @param vehicleType 车型类型
     */
    public void setVehicleType(VehicleType vehicleType) {
        this.vehicleType = vehicleType;
        Logger.i(TAG, "Vehicle type manually set to: " + vehicleType);
    }

    /**
     * 获取开启阈值
     * <p>
     * 根据车型返回不同的阈值:
     * - 纯电: 20%
     * - 增程: 25%
     * - 混动: 25%
     *
     * @return SOC 阈值 (%)
     */
    public int getStartThreshold() {
        switch (vehicleType) {
            case PURE_ELECTRIC:
                return SOC_START_THRESHOLD_PURE_ELECTRIC;
            case RANGE_EXTENDER:
            case HYBRID:
                return SOC_START_THRESHOLD_RANGE_EXTENDER;
            default:
                return SOC_START_THRESHOLD_PURE_ELECTRIC;
        }
    }

    /**
     * 获取退出阈值
     * <p>
     * 所有车型统一: 15%
     *
     * @return SOC 阈值 (%)
     */
    public int getExitThreshold() {
        return SOC_EXIT_THRESHOLD;
    }

    /**
     * 检查电量是否满足开启条件
     * <p>
     * 根据车型检查 SOC 是否达到开启阈值
     *
     * @param currentSoc 当前SOC (%)
     * @return true=电量充足, false=电量不足
     */
    public boolean isBatteryLevelSufficient(float currentSoc) {
        int threshold = getStartThreshold();
        boolean sufficient = currentSoc >= threshold;

        if (!sufficient) {
            Logger.w(TAG, String.format(
                    "电量不足: %.1f%% < %d%% (车型: %s)",
                    currentSoc, threshold, vehicleType
            ));
        } else {
            Logger.d(TAG, String.format(
                    "电量充足: %.1f%% >= %d%% (车型: %s)",
                    currentSoc, threshold, vehicleType
            ));
        }

        return sufficient;
    }

    /**
     * 检查电量是否低于退出阈值
     * <p>
     * 所有车型统一检查 SOC < 15%
     *
     * @param currentSoc 当前SOC (%)
     * @return true=需要退出, false=电量充足
     */
    public boolean shouldExitDueToLowBattery(float currentSoc) {
        boolean shouldExit = currentSoc < SOC_EXIT_THRESHOLD;

        if (shouldExit) {
            Logger.w(TAG, String.format(
                    "电量过低: %.1f%% < %d%%, 需要退出",
                    currentSoc, SOC_EXIT_THRESHOLD
            ));
        }

        return shouldExit;
    }
}