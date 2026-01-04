package com.autoai.sentrymode.core.carsignal;

import android.car.Car;
import android.car.VehiclePropertyIds;
import android.car.hardware.CarPropertyValue;
import android.car.hardware.property.CarPropertyManager;
import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.core.service.SentryService;
import com.autoai.sentrymode.core.statemachine.events.ArmedEvent;
import com.autoai.sentrymode.core.statemachine.events.DisarmedEvent;
import com.autoai.sentrymode.core.statemachine.events.GearChangedEvent;
import com.autoai.sentrymode.core.statemachine.events.SystemFaultEvent;
import com.autoai.sentrymode.utils.Logger;

/**
 * 车身信号管理器 (基于标准 Android Automotive Car API)
 * <p>
 * 职责:
 * 1. 订阅标准 Car Property 信号
 * 2. 信号去抖和过滤
 * 3. 转换为状态机事件
 * <p>
 * 使用标准 VehiclePropertyIds:
 * - EV_BATTERY_LEVEL: 电量 (SOC)
 * - IGNITION_STATE: 点火状态
 * - GEAR_SELECTION: 档位状态
 * - DOOR_LOCK: 车门锁状态 (用于设防/解防)
 *
 * @author ICC Team
 * @version 1.0
 */
public class CarSignalManager implements Car.CarServiceLifecycleListener {
    private static final String TAG = "CarSignalManager";

    // 信号 Key 定义 (用于去抖)
    private static final String SIGNAL_DOOR_LOCK = "door_lock";
    private static final String SIGNAL_SOC = "soc";
    private static final String SIGNAL_GEAR = "gear_changed";

    // 阈值常量
    private static final float SOC_LOW_THRESHOLD = 20.0f;  // 低电量阈值 20%

    // 档位常量 (VehicleGear)
    private static final int GEAR_PARK = 4;  // P档

    // 点火状态常量 (VehicleIgnitionState)
    private static final int IGNITION_STATE_OFF = 0;      // 熄火
    private static final int IGNITION_STATE_ACC = 1;      // ACC
    private static final int IGNITION_STATE_ON = 2;       // ON
    private static final int IGNITION_STATE_START = 3;    // START

    private final Context context;
    private final SentryService sentryService;
    private final Handler handler;
    private final SignalDebouncer debouncer;

    // Car Service Managers
    private Car car;
    private CarPropertyManager carPropertyManager;

    // Property Callback
    private CarPropertyEventCallback propertyCallback;

    // 当前信号缓存 (用于状态判断)
    private volatile boolean isIgnitionOn = false;
    private volatile float currentSoc = 100.0f;
    private volatile int currentGear = GEAR_PARK;
    private volatile boolean isDoorLocked = false;

    public CarSignalManager(Context context, SentryService sentryService, Handler handler) {
        this.context = context;
        this.sentryService = sentryService;
        this.handler = handler;
        this.debouncer = new SignalDebouncer(handler);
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
        unregisterPropertyListeners();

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
            registerPropertyListeners();

            // 通知 SentryService Car Service 已就绪
            // 此时可以初始化依赖 Car 实例的模块 (如 VinProvider)
            if (sentryService != null) {
                sentryService.onCarServiceReady(car);
            } else {
                Logger.w(TAG, "SentryService is null, cannot notify Car service ready");
            }
        } else {
            unregisterPropertyListeners();
        }
    }

    // ========== CarPropertyManager 初始化 ==========

    private void initCarPropertyManager() {
        try {
            carPropertyManager = (CarPropertyManager) car.getCarManager(Car.PROPERTY_SERVICE);

            if (carPropertyManager != null) {
                Logger.i(TAG, "CarPropertyManager initialized successfully");
                // 读取初始值
                readInitialValues();
            } else {
                Logger.e(TAG, "Failed to get CarPropertyManager");
            }
        } catch (Exception e) {
            Logger.e(TAG, "Failed to initialize CarPropertyManager", e);
        }
    }

    /**
     * 读取初始值
     */
    private void readInitialValues() {
        try {
            // 读取初始电量
            if (isPropertySupported(VehiclePropertyIds.EV_BATTERY_LEVEL)) {
                CarPropertyValue<Float> socValue = carPropertyManager.getProperty(
                        VehiclePropertyIds.EV_BATTERY_LEVEL, 0);
                if (socValue != null && socValue.getValue() != null) {
                    currentSoc = socValue.getValue();
                    Logger.i(TAG, "Initial SOC: " + currentSoc + "%");
                }
            }

            // 读取初始点火状态
            if (isPropertySupported(VehiclePropertyIds.IGNITION_STATE)) {
                CarPropertyValue<Integer> ignitionValue = carPropertyManager.getProperty(
                        VehiclePropertyIds.IGNITION_STATE, 0);
                if (ignitionValue != null && ignitionValue.getValue() != null) {
                    isIgnitionOn = ignitionValue.getValue() >= IGNITION_STATE_ON;
                    Logger.i(TAG, "Initial ignition state: " + isIgnitionOn);
                }
            }

            // 读取初始档位
            if (isPropertySupported(VehiclePropertyIds.GEAR_SELECTION)) {
                CarPropertyValue<Integer> gearValue = carPropertyManager.getProperty(
                        VehiclePropertyIds.GEAR_SELECTION, 0);
                if (gearValue != null && gearValue.getValue() != null) {
                    currentGear = gearValue.getValue();
                    Logger.i(TAG, "Initial gear: " + GearChangedEvent.gearToString(currentGear));
                }
            }

            // 读取初始车门锁状态
            if (isPropertySupported(VehiclePropertyIds.DOOR_LOCK)) {
                CarPropertyValue<Boolean> lockValue = carPropertyManager.getProperty(
                        VehiclePropertyIds.DOOR_LOCK, 0);
                if (lockValue != null && lockValue.getValue() != null) {
                    isDoorLocked = lockValue.getValue();
                    Logger.i(TAG, "Initial door lock: " + isDoorLocked);
                }
            }

        } catch (Exception e) {
            Logger.e(TAG, "Failed to read initial values", e);
        }
    }

    /**
     * 检查属性是否支持
     */
    private boolean isPropertySupported(int propertyId) {
        if (carPropertyManager == null) {
            return false;
        }
        try {
            return carPropertyManager.getCarPropertyConfig(propertyId) != null;
        } catch (Exception e) {
            Logger.w(TAG, "Property " + propertyId + " not supported", e);
            return false;
        }
    }

    // ========== 信号订阅 ==========

    private void registerPropertyListeners() {
        try {
            if (carPropertyManager == null) {
                Logger.w(TAG, "CarPropertyManager is null, cannot register listeners");
                return;
            }

            propertyCallback = new CarPropertyEventCallback();

            // 订阅电量变化
            if (isPropertySupported(VehiclePropertyIds.EV_BATTERY_LEVEL)) {
                carPropertyManager.registerCallback(
                        propertyCallback,
                        VehiclePropertyIds.EV_BATTERY_LEVEL,
                        CarPropertyManager.SENSOR_RATE_ONCHANGE);
                Logger.d(TAG, "Registered EV_BATTERY_LEVEL listener");
            }

            // 订阅点火状态变化
            if (isPropertySupported(VehiclePropertyIds.IGNITION_STATE)) {
                carPropertyManager.registerCallback(
                        propertyCallback,
                        VehiclePropertyIds.IGNITION_STATE,
                        CarPropertyManager.SENSOR_RATE_ONCHANGE);
                Logger.d(TAG, "Registered IGNITION_STATE listener");
            }

            // 订阅档位变化
            if (isPropertySupported(VehiclePropertyIds.GEAR_SELECTION)) {
                carPropertyManager.registerCallback(
                        propertyCallback,
                        VehiclePropertyIds.GEAR_SELECTION,
                        CarPropertyManager.SENSOR_RATE_ONCHANGE);
                Logger.d(TAG, "Registered GEAR_SELECTION listener");
            }

            // 订阅车门锁状态变化
            if (isPropertySupported(VehiclePropertyIds.DOOR_LOCK)) {
                carPropertyManager.registerCallback(
                        propertyCallback,
                        VehiclePropertyIds.DOOR_LOCK,
                        CarPropertyManager.SENSOR_RATE_ONCHANGE);
                Logger.d(TAG, "Registered DOOR_LOCK listener");
            }

        } catch (Exception e) {
            Logger.e(TAG, "Failed to register property listeners", e);
        }
    }

    private void unregisterPropertyListeners() {
        try {
            if (carPropertyManager != null && propertyCallback != null) {
                carPropertyManager.unregisterCallback(propertyCallback);
                Logger.d(TAG, "Unregistered all property listeners");
            }
        } catch (Exception e) {
            Logger.e(TAG, "Failed to unregister property listeners", e);
        }
    }

    // ========== Property 变化回调 ==========

    private class CarPropertyEventCallback implements CarPropertyManager.CarPropertyEventCallback {

        @Override
        public void onChangeEvent(CarPropertyValue value) {
            if (value == null) {
                return;
            }

            int propertyId = value.getPropertyId();

            switch (propertyId) {
                case VehiclePropertyIds.EV_BATTERY_LEVEL:
                    handleBatteryLevelChange(value);
                    break;

                case VehiclePropertyIds.IGNITION_STATE:
                    handleIgnitionStateChange(value);
                    break;

                case VehiclePropertyIds.GEAR_SELECTION:
                    handleGearChange(value);
                    break;

                case VehiclePropertyIds.DOOR_LOCK:
                    handleDoorLockChange(value);
                    break;

                default:
                    Logger.d(TAG, "Unhandled property change: " + propertyId);
            }
        }

        @Override
        public void onErrorEvent(int propId, int zone) {
            Logger.e(TAG, "Property error: propId=" + propId + ", zone=" + zone);
        }
    }

    // ========== 信号处理逻辑 ==========

    /**
     * 电量变化处理
     */
    @SuppressWarnings("unchecked")
    private void handleBatteryLevelChange(CarPropertyValue value) {
        if (value.getValue() == null) {
            return;
        }

        float soc = (Float) value.getValue();
        Logger.d(TAG, "Battery level changed: " + soc + "%");

        onSocChanged(soc);
    }

    /**
     * 点火状态变化处理
     */
    @SuppressWarnings("unchecked")
    private void handleIgnitionStateChange(CarPropertyValue value) {
        if (value.getValue() == null) {
            return;
        }

        int ignitionState = (Integer) value.getValue();
        boolean newIgnitionOn = ignitionState >= IGNITION_STATE_ON;

        Logger.i(TAG, "Ignition state changed: " + ignitionState + " (ON=" + newIgnitionOn + ")");

        onIgnitionChanged(newIgnitionOn);
    }

    /**
     * 档位变化处理
     */
    @SuppressWarnings("unchecked")
    private void handleGearChange(CarPropertyValue value) {
        if (value.getValue() == null) {
            return;
        }

        int gear = (Integer) value.getValue();
        int previousGear = currentGear;

        Logger.i(TAG, "Gear changed: " + GearChangedEvent.gearToString(previousGear) +
                " → " + GearChangedEvent.gearToString(gear));

        onGearChanged(gear, previousGear);
    }

    /**
     * 车门锁状态变化处理 (用于设防/解防判断)
     */
    @SuppressWarnings("unchecked")
    private void handleDoorLockChange(CarPropertyValue value) {
        if (value.getValue() == null) {
            return;
        }

        boolean locked = (Boolean) value.getValue();
        Logger.i(TAG, "Door lock state changed: " + locked);

        // 检测上锁→解锁 或 解锁→上锁 的变化
        boolean wasLocked = isDoorLocked;
        isDoorLocked = locked;

        if (locked && !wasLocked) {
            // 上锁 (设防)
            onAntiTheftChanged(true);
        } else if (!locked && wasLocked) {
            // 解锁 (解防)
            onAntiTheftChanged(false);
        }
    }

    /**
     * 设防/解防信号处理
     *
     * @param isArmed true=设防, false=解防
     */
    private void onAntiTheftChanged(boolean isArmed) {
        Logger.i(TAG, "Anti-theft signal changed: isArmed=" + isArmed);

        // 使用去抖器,防止信号抖动
        debouncer.debounce(SIGNAL_DOOR_LOCK, () -> {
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
        currentSoc = soc;

        // 检查低电量
        if (soc < SOC_LOW_THRESHOLD) {
            Logger.w(TAG, "Low battery detected: " + soc + "%");

            // 使用去抖器,避免频繁触发
            debouncer.debounce(SIGNAL_SOC, () ->
                    sentryService.dispatchEvent(new SystemFaultEvent(
                            SystemFaultEvent.FaultType.SOC_LOW,
                            "Battery too low: " + soc + "%"
                    ))
            );
        }
    }

    /**
     * 点火状态变化处理
     *
     * @param ignitionOn true=点火, false=熄火
     */
    private void onIgnitionChanged(boolean ignitionOn) {
        isIgnitionOn = ignitionOn;
        // 点火状态不需要去抖,直接更新缓存
        // 在解防时会用到此状态判断
    }

    /**
     * 档位变化处理
     * <p>
     * 当检测到非P档时,触发 GearChangedEvent 通知状态机立即退出哨兵模式
     * (这是安全性要求: 运行期间不得在行驶档位下继续录像)
     *
     * @param gear         当前档位
     * @param previousGear 之前档位
     */
    private void onGearChanged(int gear, int previousGear) {
        currentGear = gear;

        // 非P档时触发事件 (运行期间退出哨兵模式的关键安全机制)
        if (gear != GEAR_PARK) {
            Logger.w(TAG, "检测到非P档: " + GearChangedEvent.gearToString(gear) +
                    " (哨兵模式需要立即退出)");

            // 使用去抖器,避免档位抖动导致频繁触发
            debouncer.debounce(SIGNAL_GEAR, () -> {
                Logger.i(TAG, "Dispatching GearChangedEvent (非P档退出)");
                sentryService.dispatchEvent(new GearChangedEvent(gear, previousGear));
            });
        } else {
            Logger.d(TAG, "档位恢复P档: " + GearChangedEvent.gearToString(gear));
        }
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
        return currentGear == GEAR_PARK;
    }

    /**
     * 获取当前档位
     */
    public int getCurrentGear() {
        return currentGear;
    }

    /**
     * 是否车门已锁
     */
    public boolean isDoorLocked() {
        return isDoorLocked;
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

    /**
     * 手动注入档位变化信号 (用于测试)
     *
     * @param gear 目标档位
     */
    public void mockGearChange(int gear) {
        Logger.w(TAG, "[MOCK] Inject Gear Change: " + GearChangedEvent.gearToString(currentGear) +
                " → " + GearChangedEvent.gearToString(gear));
        int previousGear = currentGear;
        onGearChanged(gear, previousGear);
    }
}