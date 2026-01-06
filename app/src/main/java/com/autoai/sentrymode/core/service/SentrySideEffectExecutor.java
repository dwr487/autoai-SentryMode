package com.autoai.sentrymode.core.service;

import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.core.alarm.AlarmCounterManager;
import com.autoai.sentrymode.core.alarm.AlarmStatistics;
import com.autoai.sentrymode.core.carsignal.CarSignalManager;
import com.autoai.sentrymode.core.config.Config;
import com.autoai.sentrymode.core.light.LightController;
import com.autoai.sentrymode.core.network.CloudAdapter;
import com.autoai.sentrymode.core.network.EventReporter;
import com.autoai.sentrymode.core.power.PowerManager;
import com.autoai.sentrymode.core.statemachine.*;
import com.autoai.sentrymode.core.statemachine.events.*;
import com.autoai.sentrymode.core.vehicle.VinProvider;
import com.autoai.sentrymode.core.video.VideoManager;
import com.autoai.sentrymode.utils.Logger;

/**
 * 哨兵模式副作用执行器具体实现
 * <p>
 * 负责执行状态迁移时的实际业务操作:
 * - 上高压/下高压
 * - 启动/停止视频录制
 * - 启动/停止算法
 * - 定时器管理
 * <p>
 * 复用现有 Filter 逻辑进行业务执行
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentrySideEffectExecutor extends SideEffectExecutor {
    private static final String TAG = "SentrySideEffectExecutor";

    private final Context context;
    private final Handler handler;
    private final PowerManager powerManager;
    private final LightController lightController;
    private final AlarmCounterManager alarmCounter;
    private final EventReporter eventReporter;
    private VideoManager videoManager;
    private VinProvider vinProvider;
    private PreArmedConditionMonitor preArmedMonitor;
    private CarSignalManager carSignalManager;

    // TODO: 注入其他依赖模块
    // private final AlgoController algoController;

    public SentrySideEffectExecutor(Handler handler, SentryStateMachine stateMachine, Context context) {
        super(handler, stateMachine);
        this.context = context;
        this.handler = handler;

        // 初始化 PowerManager
        this.powerManager = new PowerManager(context, handler);

        // 初始化 LightController
        this.lightController = new LightController(context, handler);
        this.lightController.init();

        // 初始化 AlarmCounterManager
        this.alarmCounter = new AlarmCounterManager(context);

        // 初始化 CloudAdapter 和 EventReporter
        CloudAdapter.init(context);
        this.eventReporter = new EventReporter(CloudAdapter.getInstance());

        // VideoManager 需要在 VinProvider 可用后初始化
        // (VinProvider 依赖 Car 实例,需要等待 Car Service 连接)
        this.videoManager = null;
        this.vinProvider = null;

        // TODO: 初始化其他依赖
        // this.algoController = new AlgoController(context);
    }

    /**
     * 设置 VinProvider 并初始化 VideoManager
     * <p>
     * 必须在 Car Service 就绪后调用
     *
     * @param vinProvider VIN码提供器
     */
    public void setVinProvider(VinProvider vinProvider, Handler handler) {
        this.vinProvider = vinProvider;
        // 初始化 VideoManager
        this.videoManager = new VideoManager(context, handler, vinProvider);
        Logger.i(TAG, "VideoManager initialized with VinProvider");
    }

    /**
     * 设置 CarSignalManager 并初始化 PreArmedConditionMonitor
     * <p>
     * 必须在 CarSignalManager 就绪后调用
     *
     * @param carSignalManager 车身信号管理器
     */
    public void setCarSignalManager(CarSignalManager carSignalManager) {
        this.carSignalManager = carSignalManager;
        // 初始化 PreArmedConditionMonitor
        this.preArmedMonitor = new PreArmedConditionMonitor(
                handler,
                stateMachine,
                carSignalManager,
                powerManager
        );
        Logger.i(TAG, "PreArmedConditionMonitor initialized with CarSignalManager");
    }

    // ========== 状态进入处理 ==========

    @Override
    protected void handleEnterInit() {
        Logger.i(TAG, "Enter INIT state");
        // 初始化完成后自动触发 InitDoneEvent (在 Service 中已处理)
    }

    @Override
    protected void handleEnterInactive() {
        Logger.i(TAG, "Enter INACTIVE state - cleanup all resources");

        // 取消所有定时器
        cancelAllTimers();

        // 停止条件监控
        if (preArmedMonitor != null) {
            preArmedMonitor.stopMonitoring();
        }

        // 停止所有模块
        if (videoManager != null) {
            videoManager.stopRecording();
        }
        // TODO: algoController.stop();
        powerManager.requestHvOff();

        // 清除灯光报警
        lightController.clearWarning();

        Logger.i(TAG, "Cleanup completed");
    }

    @Override
    protected void handleEnterPreArmed() {
        Logger.i(TAG, "Enter PRE_ARMED state - start 60s delay");

        // 1. 条件预检查
        if (!checkPreArmedConditions()) {
            Logger.w(TAG, "Pre-armed conditions not met");
            triggerSystemFault(
                    SystemFaultEvent.FaultType.SYSTEM_ERROR,
                    "Pre-armed conditions check failed"
            );
            return;
        }

        // 2. 启动 60 秒延时定时器
        startPreArmedTimer();

        // 3. 启动条件持续监控 (每5秒检查一次)
        if (preArmedMonitor != null) {
            preArmedMonitor.startMonitoring();
            Logger.i(TAG, "PRE_ARMED condition monitoring started");
        } else {
            Logger.w(TAG, "PreArmedMonitor not initialized (CarSignalManager not ready)");
        }

        Logger.i(TAG, "PRE_ARMED timer started");
    }

    @Override
    protected void handleEnterActive(SentryEvent triggerEvent) {
        Logger.i(TAG, "Enter ACTIVE state - activate sentry mode");

        // 1. 停止条件监控 (已经进入激活状态)
        if (preArmedMonitor != null) {
            preArmedMonitor.stopMonitoring();
        }

        // 2. 重置报警统计 (新的哨兵周期)
        alarmCounter.resetStatistics();

        // 3. 条件检查
        if (!checkActiveConditions()) {
            Logger.w(TAG, "Active conditions not met, fail fast");
            triggerSystemFault(
                    SystemFaultEvent.FaultType.SYSTEM_ERROR,
                    "Active conditions check failed"
            );
            return;
        }

        // 4. 判断是远程还是本地触发
        boolean isRemote = triggerEvent instanceof UserStartEvent &&
                ((UserStartEvent) triggerEvent).isRemote();

        Logger.i(TAG, "Activation source: " + (isRemote ? "Remote" : "Local"));

        // 5. 执行激活流程
        if (isRemote) {
            executeRemoteActivation();
        } else {
            executeLocalActivation();
        }
    }

    @Override
    protected void handleEnterPaused() {
        Logger.i(TAG, "Enter PAUSED state - pause sentry mode");

        if (Config.PAUSED_POWER_SAVING_MODE) {
            // 策略2: 断开高压,完全停止 (省电但恢复慢)
            Logger.i(TAG, "Using power saving mode (disconnect HV)");

            // 停止录像并释放资源
            if (videoManager != null) {
                videoManager.stopRecording();
            }
            // TODO: algoController.stop();

            // 断开高压
            powerManager.requestHvOff();
        } else {
            // 策略1: 保持高压,仅暂停录制 (推荐 - 快速恢复)
            Logger.i(TAG, "Using fast resume mode (keep HV connected)");

            // 停止录像但保持资源 (Camera/Encoder 保持初始化状态)
            if (videoManager != null) {
                videoManager.stopRecording();
                // Note: pauseRecording() 需要在 VideoManager 中实现,
                // 目前使用 stopRecording(),恢复时可能需要重新初始化
            }

            // TODO: algorithmController.setSilentMode(true);
            // SDK保持运行但不触发报警

            // 高压保持连接 (不调用 powerManager.requestHvOff())
            Logger.d(TAG, "HV kept connected for fast resume");
        }

        // 启动 15 分钟超时定时器
        startPauseTimer();

        Logger.i(TAG, "PAUSED timer started (power saving: " + Config.PAUSED_POWER_SAVING_MODE + ")");
    }

    @Override
    protected void handleExitPaused(SentryState toState) {
        Logger.i(TAG, "Exit PAUSED state → " + toState.name());

        if (toState == SentryState.ACTIVE) {
            // 恢复到激活状态
            Logger.i(TAG, "Resume sentry mode from PAUSED");

            if (Config.PAUSED_POWER_SAVING_MODE) {
                // 省电模式: 需要重新上高压和初始化 (慢)
                Logger.w(TAG, "Power saving mode: need to reconnect HV (slow resume)");
                // 上高压的逻辑在 handleEnterActive() 中会执行
            } else {
                // 快速恢复模式: 高压已连接,直接恢复录制 (快)
                Logger.i(TAG, "Fast resume mode: HV already connected");

                // 恢复录像
                if (videoManager != null) {
                    videoManager.startRecording(new VideoManager.VideoCallback() {
                        @Override
                        public void onReady() {
                            Logger.i(TAG, "Video recording resumed");
                        }

                        @Override
                        public void onError(String error) {
                            Logger.e(TAG, "Video resume error: " + error);
                            triggerSystemFault(
                                    SystemFaultEvent.FaultType.SYSTEM_ERROR,
                                    "Video resume error: " + error
                            );
                        }

                        @Override
                        public void onFileGenerated(String filePath) {
                            Logger.i(TAG, "Video file generated: " + filePath);
                        }
                    });
                }

                // TODO: algorithmController.setSilentMode(false);
                // 恢复算法报警
            }
        } else if (toState == SentryState.INACTIVE) {
            // 完全退出
            Logger.i(TAG, "Exit sentry mode from PAUSED");

            // 停止所有资源
            if (videoManager != null) {
                videoManager.stopRecording();
            }
            // TODO: algoController.stop();

            // 断开高压 (如果还未断开)
            if (!Config.PAUSED_POWER_SAVING_MODE) {
                powerManager.requestHvOff();
            }
        }

        Logger.i(TAG, "PAUSED exit completed");
    }

    @Override
    protected void handleExitActive() {
        Logger.i(TAG, "Exit ACTIVE state");

        // 停止录像和算法
        if (videoManager != null) {
            videoManager.stopRecording();
        }
        // TODO: algoController.stop();

        // 下高压
        powerManager.requestHvOff();

        Logger.i(TAG, "ACTIVE exit completed");
    }

    // ========== 条件检查 ==========

    /**
     * 检查预开启条件
     */
    private boolean checkPreArmedConditions() {
        // TODO: 实现条件检查
        // return checkSOC() && !checkOTA() && !checkSensitiveRegion();
        Logger.d(TAG, "Check pre-armed conditions (TODO)");
        return true; // 临时返回 true
    }

    /**
     * 检查激活条件
     */
    private boolean  checkActiveConditions() {
        // TODO: 实现条件检查
        // return checkSOC()
        //     && checkPGear()
        //     && !checkOTA()
        //     && !checkSensitiveRegion()
        //     && videoManager.isReady();
        Logger.d(TAG, "Check active conditions (TODO)");
        return true; // 临时返回 true
    }

    // ========== 激活流程执行 (复用现有 Filter 逻辑) ==========

    /**
     * 远程控制激活流程
     * <p>
     * 注意: 网络唤醒由 T-Box 负责,ICC 只需上高压
     */
    private void executeRemoteActivation() {
        Logger.i(TAG, "Execute remote activation flow (T-Box handles network)");

        // 直接请求上高压 (30s 超时监控)
        requestHighVoltage();
    }

    /**
     * 本地控制激活流程
     * <p>
     * 注意: 网络唤醒由 T-Box 负责,ICC 只需上高压
     */
    private void executeLocalActivation() {
        Logger.i(TAG, "Execute local activation flow (T-Box handles network)");

        // 直接请求上高压 (30s 超时监控)
        requestHighVoltage();
    }

    // ========== 上高压流程 ==========

    /**
     * 请求上高压 (带 30s 超时监控)
     */
    private void requestHighVoltage() {
        Logger.i(TAG, "Request high voltage");

        powerManager.requestHvOn(new PowerManager.HvCallback() {
            @Override
            public void onHvReady() {
                onHighVoltageReady();
            }

            @Override
            public void onHvFailed(String reason) {
                onHighVoltageFailed(reason);
            }
        });
    }

    /**
     * 高压就绪回调
     */
    private void onHighVoltageReady() {
        Logger.i(TAG, "High voltage ready");

        // 启动视频和算法
        startVideoAndAlgo();
    }

    /**
     * 高压失败回调
     */
    private void onHighVoltageFailed(String reason) {
        Logger.e(TAG, "High voltage failed: " + reason);

        triggerSystemFault(
                SystemFaultEvent.FaultType.SYSTEM_ERROR,
                "HV request failed: " + reason
        );
    }

    // ========== 启动视频和算法 ==========

    /**
     * 启动视频录制和算法监控
     */
    private void startVideoAndAlgo() {
        Logger.i(TAG, "Start video and algorithm");

        if (videoManager == null) {
            Logger.e(TAG, "VideoManager not initialized (VinProvider not ready)");
            triggerSystemFault(
                    SystemFaultEvent.FaultType.SYSTEM_ERROR,
                    "VideoManager not initialized"
            );
            return;
        }

        // 启动视频录制
        videoManager.startRecording(new VideoManager.VideoCallback() {
            @Override
            public void onReady() {
                Logger.i(TAG, "Video recording ready");
                // TODO: 启动算法监控
            }

            @Override
            public void onError(String error) {
                Logger.e(TAG, "Video error: " + error);
                triggerSystemFault(
                        SystemFaultEvent.FaultType.SYSTEM_ERROR,
                        "Video error: " + error
                );
            }

            @Override
            public void onFileGenerated(String filePath) {
                Logger.i(TAG, "Video file generated: " + filePath);
                // TODO: 上传云端
            }
        });

        // TODO: 启动算法监控
        // algoController.start(new AlgoController.AlgoCallback() {
        //     @Override
        //     public void onRiskDetected(RiskLevel level, String type, String id) {
        //         handler.post(() -> {
        //             stateMachine.handleEvent(new RiskDetectedEvent(level, type, id));
        //         });
        //     }
        // });

        Logger.i(TAG, "Video recording started");
    }

    // ========== 事件处理 (不改变状态的事件) ==========

    @Override
    protected void handleRiskDetected(RiskDetectedEvent event, SentryState currentState) {
        Logger.i(TAG, "Risk detected: level=" + event.getLevel() +
                ", algorithmType=" + event.getAlgorithmType() +
                ", eventId=" + event.getEventId() +
                ", state=" + currentState);

        // 仅在 ACTIVE 状态下响应风险事件
        if (currentState != SentryState.ACTIVE) {
            Logger.w(TAG, "Ignore risk event in non-ACTIVE state: " + currentState);
            return;
        }

        // 将RiskLevel映射到AlarmLevel
        RiskDetectedEvent.RiskLevel riskLevel = event.getLevel();
        AlarmCounterManager.AlarmLevel alarmLevel = mapRiskLevelToAlarmLevel(riskLevel);

        // 处理报警计数 (应用15秒防抖规则)
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(alarmLevel);
        Logger.i(TAG, "Alarm action: " + action + " for level: " + alarmLevel);

        // 根据动作执行相应操作
        switch (action) {
            case NEW_ALARM:
                // 新报警: 触发灯光 + 开始新视频
                lightController.triggerWarning(riskLevel);
                // TODO: 开始新视频录制 (VideoManager.eventStart)

                // 上报风险事件
                if (eventReporter != null) {
                    eventReporter.reportRiskDetected(event, alarmLevel.getLevel(), null);
                }
                break;

            case UPGRADE_AND_COUNT:
                // 升级报警: 触发灯光 (从Lv1升级到Lv2)
                lightController.triggerWarning(riskLevel);
                // TODO: 标记视频等级升级

                // 上报报警升级事件
                if (eventReporter != null) {
                    eventReporter.reportAlarmUpgraded(event.getEventId(), null);
                }
                break;

            case EXTEND_VIDEO:
                // 延长视频: 不触发新灯光,仅延长当前视频
                // TODO: 延长当前视频片段
                Logger.d(TAG, "Extend current video segment");
                // 不需要上报 (内部行为)
                break;

            case IGNORE:
                // 忽略: 不做任何操作
                Logger.d(TAG, "Ignore alarm (debounced)");
                // 不需要上报 (防抖忽略)
                break;
        }

        // TODO: 标记视频片段
        // TODO: 更新UI统计数据

        Logger.i(TAG, "Risk event handled: action=" + action +
                ", statistics=" + alarmCounter.getStatistics());
    }

    /**
     * 将RiskLevel映射到AlarmLevel
     */
    private AlarmCounterManager.AlarmLevel mapRiskLevelToAlarmLevel(
            RiskDetectedEvent.RiskLevel riskLevel) {
        switch (riskLevel) {
            case LOW:
                return AlarmCounterManager.AlarmLevel.LEVEL_1;
            case HIGH:
                return AlarmCounterManager.AlarmLevel.LEVEL_2;
            default:
                return AlarmCounterManager.AlarmLevel.NONE;
        }
    }

    /**
     * 获取报警统计 (供外部查询)
     */
    public AlarmStatistics getAlarmStatistics() {
        return alarmCounter.getStatistics();
    }

    /**
     * 获取事件上报器 (供SentryService使用)
     */
    public EventReporter getEventReporter() {
        return eventReporter;
    }

    /**
     * 更新当前SOC (供CarSignalManager调用)
     */
    public void updateSoc(int soc) {
        if (eventReporter != null) {
            eventReporter.updateCurrentSoc(soc);
        }
    }
}

