package com.autoai.sentrymode.core.carsignal;

import android.car.Car;
import android.car.battery.CarBatteryManager;
import android.car.hardware.property.CarPropertyManager;
import android.car.mode.CarModeListener;
import android.car.mode.CarModeManager;
import android.car.vdppower.VdpPowerListener;
import android.car.vdppower.VdpPowerManager;
import android.content.Context;
import android.os.Handler;
import android.os.RemoteException;

import com.autoai.sentrymode.core.service.SentryService;
import com.autoai.sentrymode.core.statemachine.events.ArmedEvent;
import com.autoai.sentrymode.core.statemachine.events.DisarmedEvent;
import com.autoai.sentrymode.core.statemachine.events.SystemFaultEvent;
import com.autoai.sentrymode.utils.Logger;

/**
 * 车身信号管理器
 * <p>
 * 职责:
 * 1. 订阅 Car Service CAN 信号
 * 2. 信号去抖和过滤
 * 3. 转换为状态机事件
 * <p>
 * 订阅的信号:
 * - 设防/解防 (Anti-theft Status)
 * - SOC (电量百分比)
 * - 点火状态 (Ignition)
 * - P档状态 (Gear Position)
 * - 车模式 (Car Mode)
 *
 * @author ICC Team
 * @version 1.0
 */
public class CarSignalManager implements Car.CarServiceLifecycleListener {
    private static final String TAG = "CarSignalManager";

    // 信号 Key 定义
    private static final String SIGNAL_ANTI_THEFT = "anti_theft";
    private static final String SIGNAL_SOC = "soc";
    private static final String SIGNAL_IGNITION = "ignition";
    private static final String SIGNAL_GEAR = "gear";

    // 阈值常量
    private static final float SOC_LOW_THRESHOLD = 20.0f;  // 低电量阈值 20%

    private final Context context;
    private final SentryService sentryService;
    private final Handler handler;
    private final SignalDebouncer debouncer;

    // Car Service Managers
    private Car car;
    private CarModeManager carModeManager;
    private VdpPowerManager vdpPowerManager;
    private CarBatteryManager carBatteryManager;
    private CarPropertyManager carPropertyManager;

    // 当前信号缓存 (用于状态判断)
    private volatile boolean isIgnitionOn = false;
    private volatile float currentSoc = 100.0f;
    private volatile boolean isPGear = false;

    // Listeners
    private final CarModeListener carModeListener;
    private final VdpPowerListener vdpPowerListener;

    public CarSignalManager(Context context, SentryService sentryService, Handler handler) {
        this.context = context;
        this.sentryService = sentryService;
        this.handler = handler;
        this.debouncer = new SignalDebouncer(handler);

        // 初始化监听器
        this.carModeListener = new CarModeListenerImpl();
        this.vdpPowerListener = new VdpPowerListenerImpl();
    }

    // ========== Car Service 生命周期 ==========

    /**
     * 初始化 Car Service 连接
     */
    public void init() {
        Logger.i(TAG, "Initialize CarSignalManager");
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
        Logger.i(TAG, "Release CarSignalManager");

        debouncer.cancelAll();
        unregisterListeners();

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
            initCarManagers();
            registerListeners();
        } else {
            unregisterListeners();
        }
    }

    // ========== Car Managers 初始化 ==========

    private void initCarManagers() {
        try {
            carModeManager = (CarModeManager) car.getCarManager(Car.MODE_SERVICE);
            vdpPowerManager = (VdpPowerManager) car.getCarManager(Car.VDP_POWER_SERVICE);
            carBatteryManager = (CarBatteryManager) car.getCarManager(Car.BATTERY_SERVICE);
            carPropertyManager = (CarPropertyManager) car.getCarManager(Car.PROPERTY_SERVICE);

            Logger.i(TAG, "Car managers initialized successfully");
        } catch (Exception e) {
            Logger.e(TAG, "Failed to initialize car managers", e);
        }
    }

    // ========== 信号订阅 ==========

    private void registerListeners() {
        try {
            // 订阅车模式变化 (含设防/解防)
            if (carModeManager != null) {
                carModeManager.registerListener(carModeListener);
                Logger.d(TAG, "Registered CarModeListener");
            }

            // 订阅电源状态 (含点火)
            if (vdpPowerManager != null) {
                vdpPowerManager.registerListener(vdpPowerListener);
                Logger.d(TAG, "Registered VdpPowerListener");
            }

            // TODO: 订阅 SOC 信号 (需要具体 Property ID)
            // subscribePropertySignal(PROPERTY_ID_SOC, this::onSocChanged);

            // TODO: 订阅 P档信号 (需要具体 Property ID)
            // subscribePropertySignal(PROPERTY_ID_GEAR, this::onGearChanged);

        } catch (Exception e) {
            Logger.e(TAG, "Failed to register listeners", e);
        }
    }

    private void unregisterListeners() {
        try {
            if (carModeManager != null && carModeListener != null) {
                carModeManager.unregisterListener(carModeListener);
                Logger.d(TAG, "Unregistered CarModeListener");
            }

            if (vdpPowerManager != null && vdpPowerListener != null) {
                vdpPowerManager.unregisterListener(vdpPowerListener);
                Logger.d(TAG, "Unregistered VdpPowerListener");
            }

            // TODO: 取消订阅 Property 信号

        } catch (Exception e) {
            Logger.e(TAG, "Failed to unregister listeners", e);
        }
    }

    // ========== 信号处理逻辑 ==========

    /**
     * 设防/解防信号处理
     *
     * @param isArmed true=设防, false=解防
     */
    private void onAntiTheftChanged(boolean isArmed) {
        Logger.i(TAG, "Anti-theft signal changed: isArmed=" + isArmed);

        // 使用去抖器,防止信号抖动
        debouncer.debounce(SIGNAL_ANTI_THEFT, () -> {
            if (isArmed) {
                // 设防 → 触发 ArmedEvent
                Logger.i(TAG, "Dispatching ArmedEvent");
                sentryService.dispatchEvent(new ArmedEvent());
            } else {
                // 解防 → 触发 DisarmedEvent (需要携带点火状态)
                Logger.i(TAG, "Dispatching DisarmedEvent (ignitionOn=" + isIgnitionOn + ")");
                sentryService.dispatchEvent(new DisarmedEvent(isIgnitionOn));
            }
        });
    }

    /**
     * SOC (电量) 信号处理
     *
     * @param soc 电量百分比 (0-100)
     */
    private void onSocChanged(float soc) {
        Logger.d(TAG, "SOC changed: " + soc + "%");
        currentSoc = soc;

        // 检查低电量
        if (soc < SOC_LOW_THRESHOLD) {
            Logger.w(TAG, "Low battery detected: " + soc + "%");

            // 使用去抖器,避免频繁触发
            debouncer.debounce(SIGNAL_SOC, () -> {
                sentryService.dispatchEvent(new SystemFaultEvent(
                        SystemFaultEvent.FaultType.SOC_LOW,
                        "Battery too low: " + soc + "%"
                ));
            });
        }
    }

    /**
     * 点火状态变化处理
     *
     * @param ignitionOn true=点火, false=熄火
     */
    private void onIgnitionChanged(boolean ignitionOn) {
        Logger.i(TAG, "Ignition state changed: " + ignitionOn);
        isIgnitionOn = ignitionOn;

        // 点火状态不需要去抖,直接更新缓存
        // 在解防时会用到此状态判断
    }

    /**
     * P档状态变化处理
     *
     * @param inPGear true=P档, false=非P档
     */
    private void onGearChanged(boolean inPGear) {
        Logger.d(TAG, "Gear changed: inPGear=" + inPGear);
        isPGear = inPGear;

        // P档状态用于条件检查,暂不触发事件
    }

    // ========== 公共接口 (供 ConditionChecker 调用) ==========

    /**
     * 获取当前点火状态
     */
    public boolean isIgnitionOn() {
        return isIgnitionOn;
    }

    /**
     * 获取当前 SOC
     */
    public float getCurrentSoc() {
        return currentSoc;
    }

    /**
     * 是否处于 P 档
     */
    public boolean isPGear() {
        return isPGear;
    }

    // ========== CarModeListener 实现 ==========

    private class CarModeListenerImpl implements CarModeListener {
        @Override
        public void onCarModeChanged(int mode) {
            Logger.d(TAG, "Car mode changed: " + mode);

            // TODO: 根据具体的 mode 值判断设防/解防
            // 示例: 假设 mode == 10 表示设防, mode == 0 表示解防
            // onAntiTheftChanged(mode == 10);
        }

        @Override
        public void onServiceModeStateChanged(int state, String desc) {
            Logger.d(TAG, "Service mode state changed: state=" + state + ", desc=" + desc);
        }

        @Override
        public void onRemoteException(RemoteException e) {
            Logger.e(TAG, "CarModeListener remote exception", e);
        }
    }

    // ========== VdpPowerListener 实现 ==========

    private class VdpPowerListenerImpl implements VdpPowerListener {
        @Override
        public void onPowerStateChanged(int state) {
            Logger.d(TAG, "VDP power state changed: " + state);

            // TODO: 根据具体的 state 值判断点火状态
            // 示例: 假设 state == 2 表示点火, state == 0 表示熄火
            // onIgnitionChanged(state == 2);
        }

        @Override
        public void onRemoteException(RemoteException e) {
            Logger.e(TAG, "VdpPowerListener remote exception", e);
        }
    }

    // ========== 测试接口 (Mock 信号注入) ==========

    /**
     * 手动注入设防信号 (用于测试)
     */
    public void mockArmedSignal() {
        Logger.w(TAG, "[MOCK] Inject Armed signal");
        onAntiTheftChanged(true);
    }

    /**
     * 手动注入解防信号 (用于测试)
     */
    public void mockDisarmedSignal(boolean ignitionOn) {
        Logger.w(TAG, "[MOCK] Inject Disarmed signal (ignition=" + ignitionOn + ")");
        this.isIgnitionOn = ignitionOn;
        onAntiTheftChanged(false);
    }

    /**
     * 手动注入低电量信号 (用于测试)
     */
    public void mockLowBatterySignal(float soc) {
        Logger.w(TAG, "[MOCK] Inject Low Battery signal (" + soc + "%)");
        onSocChanged(soc);
    }
}