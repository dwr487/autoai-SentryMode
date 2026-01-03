package com.autoai.sentrymode.core.statemachine;

import android.os.Handler;
import android.os.Looper;

import com.autoai.sentrymode.core.statemachine.events.*;
import com.autoai.sentrymode.utils.Logger;

/**
 * 哨兵模式状态机核心
 *
 * 设计原则:
 * 1. 单一事实源 (Single Source of Truth)
 * 2. 状态迁移与副作用分离
 * 3. 线程安全 (synchronized)
 * 4. 异常优先级最高
 * 5. 所有状态变化通过 handleEvent() 触发
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentryStateMachine {
    private static final String TAG = "SentryStateMachine";

    private final Object stateLock = new Object();
    private SentryState currentState = SentryState.INIT;

    private SideEffectExecutor sideEffectExecutor;
    private final Handler mainHandler;
    private StateChangeListener stateChangeListener;

    /**
     * 状态变化监听器
     */
    public interface StateChangeListener {
        /**
         * 状态变化回调 (主线程)
         *
         * @param from         原状态
         * @param to           新状态
         * @param triggerEvent 触发事件
         */
        void onStateChanged(SentryState from, SentryState to, SentryEvent triggerEvent);
    }

    public SentryStateMachine(SideEffectExecutor sideEffectExecutor) {
        this.sideEffectExecutor = sideEffectExecutor;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    public void setStateChangeListener(StateChangeListener listener) {
        this.stateChangeListener = listener;
    }

    /**
     * 设置副作用执行器 (用于解决循环依赖)
     */
    public void setSideEffectExecutor(SideEffectExecutor sideEffectExecutor) {
        this.sideEffectExecutor = sideEffectExecutor;
    }

    /**
     * 获取当前状态
     *
     * @return 当前状态
     */
    public SentryState getCurrentState() {
        synchronized (stateLock) {
            return currentState;
        }
    }

    /**
     * 处理事件 (唯一状态变化入口)
     *
     * @param event 触发事件
     * @return 新状态
     */
    public SentryState handleEvent(SentryEvent event) {
        synchronized (stateLock) {
            SentryState previousState = currentState;
            SentryState nextState = reducer(currentState, event);

            if (nextState != currentState) {
                Logger.i(TAG, String.format(
                        "State Transition: %s → %s, Event: %s",
                        previousState.name(),
                        nextState.name(),
                        event.getEventName()
                ));

                transitionTo(nextState, event);

                // 通知监听器 (主线程)
                if (stateChangeListener != null) {
                    final SentryState from = previousState;
                    final SentryState to = nextState;
                    mainHandler.post(() ->
                            stateChangeListener.onStateChanged(from, to, event)
                    );
                }
            } else {
                Logger.d(TAG, String.format(
                        "State Unchanged: %s, Event: %s",
                        currentState.name(),
                        event.getEventName()
                ));

                // 状态未变化,但事件可能需要副作用处理
                if (sideEffectExecutor != null) {
                    sideEffectExecutor.onEvent(event, currentState);
                }
            }

            return currentState;
        }
    }

    /**
     * 状态转换 Reducer (纯函数)
     * <p>
     * 根据当前状态和事件计算下一状态
     * 不执行任何副作用,仅做状态计算
     *
     * @param current 当前状态
     * @param event   触发事件
     * @return 下一状态
     */
    private SentryState reducer(SentryState current, SentryEvent event) {
        // ===== 异常事件优先处理 (可在任意状态触发) =====
        if (event instanceof SystemFaultEvent) {
            Logger.w(TAG, "System Fault detected: " + event.getEventName());
            return SentryState.INACTIVE;
        }

        // HvTimeoutEvent 也是异常事件,强制退出
        if (event instanceof com.autoai.sentrymode.core.statemachine.events.HvTimeoutEvent) {
            Logger.w(TAG, "HV timeout, force exit to INACTIVE");
            return SentryState.INACTIVE;
        }

        // GearChangedEvent 在 PRE_ARMED/ACTIVE/PAUSED 状态下,非P档时强制退出
        // (安全要求: 哨兵模式只能在驻车状态下运行)
        if (event instanceof GearChangedEvent) {
            GearChangedEvent gearEvent = (GearChangedEvent) event;
            if (!gearEvent.isInParkGear()) {
                // 仅在运行相关状态下处理非P档事件
                if (current == SentryState.PRE_ARMED ||
                    current == SentryState.ACTIVE ||
                    current == SentryState.PAUSED) {
                    Logger.w(TAG, "Non-P gear detected in " + current +
                            " (gear=" + gearEvent.getGearDescription() + "), force exit");
                    return SentryState.INACTIVE;
                }
            }
        }

        // ===== 正常状态流转 =====
        switch (current) {
            case INIT:
                if (event instanceof InitDoneEvent) {
                    return SentryState.INACTIVE;
                }
                break;

            case INACTIVE:
                if (event instanceof ArmedEvent || event instanceof UserStartEvent) {
                    // 锁车设防或用户手动开启 → 进入预开启状态
                    return SentryState.PRE_ARMED;
                } else if (event instanceof ScheduleTriggeredEvent) {
                    // 预约时间触发 → 直接激活（跳过预开启状态）
                    Logger.i(TAG, "Schedule triggered, activating sentry mode");
                    return SentryState.ACTIVE;
                }
                break;

            case PRE_ARMED:
                if (event instanceof PreArmedTimeoutEvent) {
                    // 延时 60s 到期 → 激活 (条件检查由副作用执行器完成)
                    return SentryState.ACTIVE;
                } else if (event instanceof DisarmedEvent || event instanceof UserStopEvent) {
                    // 解防或用户停止 → 回到未激活
                    return SentryState.INACTIVE;
                }
                break;

            case ACTIVE:
                if (event instanceof DisarmedEvent) {
                    DisarmedEvent de = (DisarmedEvent) event;
                    if (!de.isIgnitionOn()) {
                        // 解防但未点火 → 暂停
                        return SentryState.PAUSED;
                    } else {
                        // 点火 → 直接退出
                        return SentryState.INACTIVE;
                    }
                } else if (event instanceof UserStopEvent) {
                    // 用户手动停止 → 退出
                    return SentryState.INACTIVE;
                }
                // 风险事件不改变状态,由副作用执行器处理录像
                break;

            case PAUSED:
                if (event instanceof ArmedEvent) {
                    // 重新设防 → 恢复激活
                    return SentryState.ACTIVE;
                } else if (event instanceof PauseTimeoutEvent) {
                    // 15 分钟超时 → 退出
                    return SentryState.INACTIVE;
                } else if (event instanceof UserStopEvent) {
                    // 用户手动停止 → 退出
                    return SentryState.INACTIVE;
                }
                break;
        }

        return current; // 无匹配规则,状态不变
    }

    /**
     * 执行状态迁移
     */
    private void transitionTo(SentryState targetState, SentryEvent triggerEvent) {
        SentryState previousState = currentState;

        // 1. 退出旧状态 (传递目标状态用于策略选择)
        exitState(previousState, targetState);

        // 2. 更新状态
        currentState = targetState;

        // 3. 进入新状态 (执行副作用)
        enterState(targetState, triggerEvent);
    }

    /**
     * 退出状态时的清理工作
     *
     * @param state 当前状态
     * @param toState 目标状态
     */
    private void exitState(SentryState state, SentryState toState) {
        Logger.d(TAG, "Exit state: " + state.name() + " → " + toState.name());
        if (sideEffectExecutor != null) {
            sideEffectExecutor.onExitState(state, toState);
        }
    }

    /**
     * 进入状态时的初始化工作
     */
    private void enterState(SentryState state, SentryEvent triggerEvent) {
        Logger.d(TAG, "Enter state: " + state.name());
        if (sideEffectExecutor != null) {
            sideEffectExecutor.onEnterState(state, triggerEvent);
        }
    }

    /**
     * 强制重置到指定状态 (仅用于异常恢复)
     * 警告: 此方法跳过正常状态流转,仅在紧急情况使用
     *
     * @param state 目标状态
     */
    public void forceReset(SentryState state) {
        synchronized (stateLock) {
            Logger.w(TAG, "Force reset state from " + currentState + " to " + state);
            currentState = state;
        }
    }
}
