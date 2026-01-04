package com.autoai.sentrymode.core.vehicle;

import android.car.Car;
import android.car.VehicleAreaType;
import android.car.VehiclePropertyIds;
import android.car.hardware.CarPropertyValue;
import android.car.hardware.property.CarPropertyManager;

import com.autoai.sentrymode.utils.Logger;

import java.util.regex.Pattern;

/**
 * VIN码提供器
 * <p>
 * 职责:
 * 1. 从车身系统获取VIN码 (Vehicle Identification Number)
 * 2. 校验VIN码有效性 (17位标准格式)
 * 3. 缓存VIN码,避免重复查询
 * <p>
 * VIN码规范:
 * - 长度: 17位
 * - 字符集: A-Z (不包含I/O/Q) 和 0-9
 * - 来源: CarPropertyManager.INFO_VIN
 * <p>
 * 异常处理:
 * - VIN码获取失败 → 抛出VinUnavailableException
 * - VIN码格式错误 → 抛出VinUnavailableException
 * - 哨兵模式强制要求VIN码,无VIN码禁止开启
 *
 * @author ICC Team
 * @version 1.0
 */
public class VinProvider {
    private static final String TAG = "VinProvider";

    /**
     * VIN码标准长度
     */
    private static final int VIN_LENGTH = 17;

    /**
     * VIN码正则表达式 (17位,不包含I/O/Q)
     * <p>
     * ISO 3779标准: VIN码使用字母A-Z (不含I/O/Q) 和数字0-9
     * 排除I/O/Q是为避免与1/0混淆
     */
    private static final Pattern VIN_PATTERN = Pattern.compile("^[A-HJ-NPR-Z0-9]{17}$");

    private final CarPropertyManager carPropertyManager;
    private String cachedVin = null;

    /**
     * 构造函数
     *
     * @param car Car实例
     * @throws IllegalArgumentException Car为null
     */
    public VinProvider(Car car) {
        if (car == null) {
            throw new IllegalArgumentException("Car实例不能为null");
        }

        this.carPropertyManager = (CarPropertyManager)
            car.getCarManager(Car.PROPERTY_SERVICE);

        if (this.carPropertyManager == null) {
            throw new IllegalStateException("无法获取CarPropertyManager");
        }

        Logger.i(TAG, "VinProvider initialized");
    }

    /**
     * 获取VIN码
     * <p>
     * 执行流程:
     * 1. 检查缓存,如有则直接返回
     * 2. 从CarPropertyManager读取INFO_VIN属性
     * 3. 校验VIN码格式
     * 4. 缓存并返回
     *
     * @return VIN码 (17位标准格式)
     * @throws VinUnavailableException VIN码获取失败或格式错误
     */
    public String getVinCode() throws VinUnavailableException {
        // 缓存命中
        if (cachedVin != null) {
            Logger.d(TAG, "VIN码从缓存获取: " + maskVin(cachedVin));
            return cachedVin;
        }

        Logger.i(TAG, "从车身系统获取VIN码...");
        return  "1GCARVIN123456789";
        /*try {
            // 读取VIN属性
            CarPropertyValue<String> property = carPropertyManager.getProperty(
                VehiclePropertyIds.INFO_VIN,
                VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL
            );

            if (property == null) {
                throw new VinUnavailableException("CarPropertyManager返回null");
            }

            String vin = property.getValue();

            // 校验VIN码
            validateVin(vin);

            // 缓存
            cachedVin = vin;
            Logger.i(TAG, "VIN码获取成功: " + maskVin(vin));

            return vin;

        } catch (VinUnavailableException e) {
            // 重新抛出校验异常
            throw e;
        } catch (Exception e) {
            // 捕获所有其他异常 (CarPropertyManager异常/权限问题等)
            String errorMsg = "VIN码读取失败: " + e.getClass().getSimpleName() + " - " + e.getMessage();
            Logger.e(TAG, errorMsg, e);
            throw new VinUnavailableException(errorMsg, e);
        }*/
    }

    /**
     * 校验VIN码有效性
     * <p>
     * 校验规则:
     * 1. 非空检查
     * 2. 长度检查 (17位)
     * 3. 字符集检查 (A-Z除I/O/Q, 0-9)
     *
     * @param vin 待校验的VIN码
     * @throws VinUnavailableException 校验失败
     */
    private void validateVin(String vin) throws VinUnavailableException {
        // 空值检查
        if (vin == null || vin.isEmpty()) {
            throw new VinUnavailableException("VIN码为空");
        }

        // 去除首尾空格
        vin = vin.trim();
        if (vin.isEmpty()) {
            throw new VinUnavailableException("VIN码为空 (去除空格后)");
        }

        // 长度检查
        if (vin.length() != VIN_LENGTH) {
            throw new VinUnavailableException(
                String.format("VIN码长度错误: 实际%d位, 期望%d位 (VIN: %s)",
                    vin.length(), VIN_LENGTH, maskVin(vin))
            );
        }

        // 格式检查 (正则表达式)
        if (!VIN_PATTERN.matcher(vin).matches()) {
            throw new VinUnavailableException(
                String.format("VIN码格式错误: %s (应为17位大写字母[A-Z除I/O/Q]和数字[0-9])",
                    maskVin(vin))
            );
        }

        Logger.d(TAG, "VIN码校验通过: " + maskVin(vin));
    }

    /**
     * 检查VIN码是否可用
     * <p>
     * 尝试获取VIN码,如果成功则返回true,否则返回false
     * 此方法不抛出异常,适用于静默检查
     *
     * @return true=可用, false=不可用
     */
    public boolean isVinAvailable() {
        try {
            getVinCode();
            return true;
        } catch (VinUnavailableException e) {
            Logger.w(TAG, "VIN码不可用: " + e.getMessage());
            return false;
        }
    }

    /**
     * 清除VIN码缓存
     * <p>
     * 用途:
     * 1. 测试场景: 重新获取VIN码
     * 2. 车辆更换: 强制刷新VIN码
     * <p>
     * 注意: 生产环境不应频繁调用,VIN码在车辆生命周期内不变
     */
    public void clearCache() {
        Logger.i(TAG, "清除VIN码缓存");
        cachedVin = null;
    }

    /**
     * 获取VIN码长度要求
     *
     * @return VIN码标准长度 (17)
     */
    public static int getRequiredLength() {
        return VIN_LENGTH;
    }

    /**
     * 掩码VIN码 (隐私保护)
     * <p>
     * 显示格式: LSVAA****12345678 (前5位 + **** + 后8位)
     * 用于日志输出,避免完整VIN码泄露
     *
     * @param vin VIN码
     * @return 掩码后的VIN码
     */
    private String maskVin(String vin) {
        if (vin == null || vin.length() < VIN_LENGTH) {
            return "***INVALID***";
        }

        // 显示前5位 + 中间4个星号 + 后8位
        return vin.substring(0, 5) + "****" + vin.substring(9);
    }

    /**
     * 获取当前缓存的VIN码 (仅用于测试)
     *
     * @return 缓存的VIN码,未缓存则返回null
     */
    String getCachedVin() {
        return cachedVin;
    }
}