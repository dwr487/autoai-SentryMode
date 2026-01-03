package com.autoai.sentrymode.core.statemachine;

import android.os.Handler;

import com.autoai.sentrymode.core.statemachine.events.*;
import com.autoai.sentrymode.utils.Logger;

/**
 * 副作用执行器
 * <p>
 * 职责:
 * 1. 响应状态迁移,执行实际业务操作
 * 2. 管理定时器
 * 3. 异常回调状态机
 * 4. 不保存状态,状态由 StateMachine 管理
 *
 * @author ICC Team
 * @version 1.0
 */
public abstract class SideEffectExecutor {
    private static final String TAG = "SideEffectExecutor";
    protected static final long PRE_ARMED_DELAY = 60 * 1000;      // 60 秒
    protected static final long PAUSE_TIMEOUT = 15 * 60 * 1000;   // 15 分钟

    protected final Handler handler;
    protected SentryStateMachine stateMachine;

    // 定时器 Runnable
    private Runnable preArmedTimer;
    private Runnable pauseTimer;

    public SideEffectExecutor(Handler handler, SentryStateMachine stateMachine) {
        this.handler = handler;
        this.stateMachine = stateMachine;
    }

    /**
     * 设置状态机引用 (用于解决循环依赖)
     */
    public void setStateMachine(SentryStateMachine stateMachine) {
        this.stateMachine = stateMachine;
    }

    /**
     * 进入状态时的副作用
     *
     * @param state        目标状态
     * @param triggerEvent 触发事件
     */
    public final void onEnterState(SentryState state, SentryEvent triggerEvent) {
        Logger.i(TAG, "Enter state: " + state.name() + " by " + triggerEvent.getEventName());

        switch (state) {
            case INIT:
                handleEnterInit();
                break;

            case INACTIVE:
                handleEnterInactive();
                break;

            case PRE_ARMED:
                handleEnterPreArmed();
                break;

            case ACTIVE:
                handleEnterActive(triggerEvent);
                break;

            case PAUSED:
                handleEnterPaused();
                break;
        }
    }

    /**
     * 处理不改变状态的事件
     * <p>
     * 某些事件不会触发状态迁移,但需要执行副作用
     * 例如: RiskDetectedEvent 在 ACTIVE 状态下触发灯光报警
     *
     * @param event 事件
     * @param currentState 当前状态
     */
    public void onEvent(SentryEvent event, SentryState currentState) {
        if (event instanceof RiskDetectedEvent) {
            handleRiskDetected((RiskDetectedEvent) event, currentState);
        }
    }

    /**
     * 处理风险检测事件 (子类可覆盖)
     *
     * @param event 风险事件
     * @param currentState 当前状态
     */
    protected void handleRiskDetected(RiskDetectedEvent event, SentryState currentState) {
        // 默认空实现,子类按需覆盖
    }

    /**
     * 退出状态时的副作用
     *
     * @param state 当前状态
     * @param toState 目标状态 (用于 PAUSED 退出时的策略选择)
     */
    public final void onExitState(SentryState state, SentryState toState) {
        Logger.i(TAG, "Exit state: " + state.name() + " → " + toState.name());

        switch (state) {
            case PRE_ARMED:
                cancelPreArmedTimer();
                break;

            case ACTIVE:
                handleExitActive();
                break;

            case PAUSED:
                cancelPauseTimer();
                handleExitPaused(toState);
                break;
        }
    }

    // ========== 子类需实现的抽象方法 ==========

    /**
     * 初始化状态处理
     */
    protected abstract void handleEnterInit();

    /**
     * 未激活状态处理 (清理资源)
     */
    protected abstract void handleEnterInactive();

    /**
     * 预开启状态处理 (启动 60s 延时)
     */
    protected abstract void handleEnterPreArmed();

    /**
     * 激活状态处理 (上高压、启动视频和算法)
     *
     * @param triggerEvent 触发事件 (用于判断 Remote/Local)
     */
    protected abstract void handleEnterActive(SentryEvent triggerEvent);

    /**
     * 暂停状态处理 (停止录像、启动 15min 超时)
     */
    protected abstract void handleEnterPaused();

    /**
     * 退出激活状态处理 (停止录像、下高压)
     */
    protected abstract void handleExitActive();

    /**
     * 退出暂停状态处理 (根据目标状态选择恢复或退出策略)
     *
     * @param toState 目标状态 (ACTIVE=恢复, INACTIVE=退出)
     */
    protected abstract void handleExitPaused(SentryState toState);

    // ========== 定时器管理 ==========

    /**
     * 启动预开启延时定时器 (60s)
     */
    protected void startPreArmedTimer() {
        cancelPreArmedTimer();
        preArmedTimer = () -> {
            Logger.i(TAG, "PRE_ARMED timeout, trigger activation");
            stateMachine.handleEvent(new PreArmedTimeoutEvent());
        };
        handler.postDelayed(preArmedTimer, PRE_ARMED_DELAY);
    }

    /**
     * 取消预开启定时器
     */
    protected void cancelPreArmedTimer() {
        if (preArmedTimer != null) {
            handler.removeCallbacks(preArmedTimer);
            preArmedTimer = null;
        }
    }

    /**
     * 启动暂停超时定时器 (15min)
     */
    protected void startPauseTimer() {
        cancelPauseTimer();
        pauseTimer = () -> {
            Logger.i(TAG, "PAUSED timeout, exit to INACTIVE");
            stateMachine.handleEvent(new PauseTimeoutEvent());
        };
        handler.postDelayed(pauseTimer, PAUSE_TIMEOUT);
    }

    /**
     * 取消暂停定时器
     */
    protected void cancelPauseTimer() {
        if (pauseTimer != null) {
            handler.removeCallbacks(pauseTimer);
            pauseTimer = null;
        }
    }

    /**
     * 取消所有定时器
     */
    protected void cancelAllTimers() {
        cancelPreArmedTimer();
        cancelPauseTimer();
    }

    /**
     * 触发系统故障事件
     *
     * @param faultType   故障类型
     * @param description 故障描述
     */
    protected void triggerSystemFault(SystemFaultEvent.FaultType faultType, String description) {
        Logger.e(TAG, "Trigger system fault: " + faultType + " - " + description);
        stateMachine.handleEvent(new SystemFaultEvent(faultType, description));
    }
}
