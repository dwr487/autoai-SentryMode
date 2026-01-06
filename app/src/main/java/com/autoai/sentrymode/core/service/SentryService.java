package com.autoai.sentrymode.core.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;

import androidx.core.app.NotificationManagerCompat;

import com.autoai.sentrymode.SentryApplication;
import com.autoai.sentrymode.core.carsignal.CarSignalManager;
import com.autoai.sentrymode.core.statemachine.*;
import com.autoai.sentrymode.core.statemachine.events.*;
import com.autoai.sentrymode.core.vehicle.VinProvider;
import com.autoai.sentrymode.utils.Logger;
import android.car.Car;

/**
 * ICC 哨兵模式主控 Service
 * <p>
 * 职责:
 * 1. 状态机唯一持有者
 * 2. 接收外部控制指令 (Intent)
 * 3. 订阅车身信号
 * 4. 管理各子模块生命周期
 * <p>
 * 设计原则:
 * - 所有状态变化必须通过状态机
 * - 禁止直接控制 Video/Power/Algo 模块
 * - Foreground Service 保活
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentryService extends Service implements SentryStateMachine.StateChangeListener {
    private static final String TAG = "SentryService";
    private static final int NOTIFICATION_ID = 1001;
    private static final String CHANNEL_ID = "sentry_mode_channel";
    private static final String WORKER_THREAD_NAME = "sentry_worker";

    // Intent Extra Keys
    public static final String EXTRA_COMMAND = "command";
    public static final String EXTRA_SOURCE = "source";
    public static final String EXTRA_SCHEDULE_ID = "schedule_id";

    public static final int CMD_START = 1;
    public static final int CMD_STOP = 2;
    public static final int CMD_SCHEDULE = 3;  // 预约触发命令
    public static final int SOURCE_LOCAL = 1;
    public static final int SOURCE_REMOTE = 2;

    // 核心组件
    private SentryStateMachine stateMachine;
    private SentrySideEffectExecutor sideEffectExecutor;

    // Worker Thread
    private HandlerThread workerThread;
    private Handler workerHandler;

    // 子模块
    private CarSignalManager carSignalManager;
    private VinProvider vinProvider;
    // private VideoManager videoManager;  // TODO: 阶段 5
    // private PowerManager powerManager;  // TODO: 阶段 3

    private boolean isServiceStarted = false;

    @Override
    public void onCreate() {
        super.onCreate();
        Logger.i(TAG, "Service onCreate");

        // 1. 启动前台服务
        startForegroundService();

        // 2. 初始化 Worker Thread
        workerThread = new HandlerThread(WORKER_THREAD_NAME);
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());

        // 3. 初始化状态机
        initStateMachine();

        // 4. 初始化子模块 (TODO)
        initModules();

        // 5. 订阅车身信号 (TODO)
        subscribeCarSignals();

        // 6. 触发初始化完成事件
        workerHandler.post(() -> {
            stateMachine.handleEvent(new InitDoneEvent());
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Logger.i(TAG, "Service onStartCommand");

        if (intent != null) {
            handleCommand(intent);
        }

        isServiceStarted = true;
        // 返回 START_STICKY: 服务被杀死后会自动重启(常驻进程)
        // Intent 会为 null,需要在 handleCommand 中处理
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        // TODO: 实现 AIDL 接口
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Logger.i(TAG, "Service onDestroy");

        // 清理资源
        cleanup();

        // 停止前台服务
        stopForeground(true);

        // 停止 Worker Thread
        if (workerThread != null) {
            workerThread.quitSafely();
        }

        isServiceStarted = false;

        // 注意: 不杀死进程,让系统根据 START_STICKY 决定是否重启
        // 这样服务被杀死后可以自动恢复(常驻进程特性)
    }

    // ========== 状态机初始化 ==========

    private void initStateMachine() {
        // 创建状态机
        stateMachine = new SentryStateMachine(null);
        stateMachine.setStateChangeListener(this);

        // 创建副作用执行器
        sideEffectExecutor = new SentrySideEffectExecutor(
                workerHandler,
                stateMachine,
                this
        );

        // 将副作用执行器设置到状态机
        stateMachine.setSideEffectExecutor(sideEffectExecutor);

        Logger.i(TAG, "State machine initialized");
    }

    // ========== 模块初始化 ==========

    private void initModules() {
        // 初始化 CarSignalManager
        carSignalManager = new CarSignalManager(
                this,
                this,
                workerHandler
        );

        // 设置 CarSignalManager 到 SideEffectExecutor
        // (用于初始化 PreArmedConditionMonitor)
        if (sideEffectExecutor != null && carSignalManager != null) {
            sideEffectExecutor.setCarSignalManager(carSignalManager);
            Logger.i(TAG, "CarSignalManager set to SideEffectExecutor");
        }

        // TODO: 初始化其他子模块
        // powerManager = new PowerManager(context);

        Logger.i(TAG, "Modules initialized");
    }

    private void subscribeCarSignals() {
        // 初始化 Car Service 连接并订阅信号
        if (carSignalManager != null) {
            carSignalManager.init();
            Logger.i(TAG, "Car signals subscription initiated");
        }
    }

    /**
     * Car Service 连接成功回调
     * <p>
     * 由 CarSignalManager 在 Car Service ready 时调用
     * 在此初始化依赖 Car 实例的模块
     *
     * @param car Car 实例
     */
    public void onCarServiceReady(Car car) {
        Logger.i(TAG, "Car Service ready, initialize VinProvider and VideoManager");

        workerHandler.post(() -> {
            try {
                // 创建 VinProvider
                VinProvider vinProvider = new VinProvider(car);
                Logger.i(TAG, "VinProvider created successfully");

                // 设置到 SideEffectExecutor
                if (sideEffectExecutor != null) {
                    sideEffectExecutor.setVinProvider(vinProvider, workerHandler);
                    Logger.i(TAG, "VinProvider set to SideEffectExecutor, VideoManager initialized");
                } else {
                    Logger.e(TAG, "SideEffectExecutor is null, cannot set VinProvider");
                }
            } catch (Exception e) {
                Logger.e(TAG, "Failed to initialize VinProvider: " + e.getMessage(), e);
                // VinProvider 初始化失败不应阻止服务运行，但会导致录像功能不可用
            }
        });
    }

    // ========== Intent 命令处理 ==========

    private void handleCommand(Intent intent) {
        int command = intent.getIntExtra(EXTRA_COMMAND, -1);
        int source = intent.getIntExtra(EXTRA_SOURCE, SOURCE_LOCAL);

        Logger.i(TAG, "Handle command: " + command + ", source: " + source);

        boolean isRemote = (source == SOURCE_REMOTE);

        workerHandler.post(() -> {
            switch (command) {
                case CMD_START:
                    stateMachine.handleEvent(new UserStartEvent(isRemote));
                    break;

                case CMD_STOP:
                    stateMachine.handleEvent(new UserStopEvent(isRemote));
                    break;

                case CMD_SCHEDULE:
                    String scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID);
                    Logger.i(TAG, "Schedule triggered: " + scheduleId);
                    stateMachine.handleEvent(new ScheduleTriggeredEvent(scheduleId));
                    break;

                default:
                    Logger.w(TAG, "Unknown command: " + command);
            }
        });
    }

    // ========== 车身信号回调 (TODO) ==========

    private void onAntiTheftChanged(int status) {
        Logger.i(TAG, "Anti-theft status changed: " + status);

        workerHandler.post(() -> {
            if (status == 1) { // 设防
                stateMachine.handleEvent(new ArmedEvent());
            } else { // 解防
                // TODO: 判断点火状态
                boolean ignitionOn = false;
                stateMachine.handleEvent(new DisarmedEvent(ignitionOn));
            }
        });
    }

    private void onSocChanged(float soc) {
        Logger.i(TAG, "SOC changed: " + soc);

        // 检查电量是否过低
        if (soc < 20.0f && stateMachine.getCurrentState() == SentryState.ACTIVE) {
            workerHandler.post(() -> {
                stateMachine.handleEvent(new SystemFaultEvent(
                        SystemFaultEvent.FaultType.SOC_LOW,
                        "SOC too low: " + soc
                ));
            });
        }
    }

    // ========== 状态机监听器 ==========

    @Override
    public void onStateChanged(SentryState from, SentryState to, SentryEvent triggerEvent) {
        Logger.i(TAG, "State changed: " + from + " → " + to);

        // 1. 上报云端 (状态变化事件)
        if (sideEffectExecutor != null && sideEffectExecutor.getEventReporter() != null) {
            sideEffectExecutor.getEventReporter().reportStateChange(from, to, triggerEvent);
            // 同时更新EventReporter的当前状态
            sideEffectExecutor.getEventReporter().updateCurrentState(to);
        }

        // TODO: 更新 UI 状态 (通过LiveData/Broadcast)
        // TODO: 更新 AIDL 回调 (给第三方应用)

        // 注意: 哨兵模式是常驻进程,不应该因为状态变为 INACTIVE 而停止服务
        // INACTIVE 只是表示"未激活",服务继续运行,随时准备响应新的事件
        // 状态机会根据车身信号(设防/解防/用户指令)自动在各状态间切换
    }

    // ========== Foreground Service ==========

    private void startForegroundService() {
        Context context = getApplicationContext();
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "哨兵模式服务",
                NotificationManager.IMPORTANCE_LOW
        );
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }

        Notification.Builder builder = new Notification.Builder(context, CHANNEL_ID)
                .setContentTitle("哨兵模式")
                .setContentText("服务运行中...")
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock); // TODO: 替换为实际图标

        startForeground(NOTIFICATION_ID, builder.build());
        Logger.i(TAG, "Foreground service started");
    }

    // ========== 资源清理 ==========

    private void cleanup() {
        Logger.i(TAG, "Cleanup resources");

        // 清理 CarSignalManager
        if (carSignalManager != null) {
            carSignalManager.release();
        }

        // TODO: 清理其他模块
        // if (videoManager != null) videoManager.release();
        // if (powerManager != null) powerManager.release();
    }

    // ========== 公共接口 ==========

    /**
     * 获取当前状态
     */
    public SentryState getCurrentState() {
        return stateMachine != null ? stateMachine.getCurrentState() : SentryState.INIT;
    }

    /**
     * 发送事件到状态机 (供子模块使用)
     */
    public void dispatchEvent(SentryEvent event) {
        if (workerHandler != null && stateMachine != null) {
            workerHandler.post(() -> stateMachine.handleEvent(event));
        }
    }
}
