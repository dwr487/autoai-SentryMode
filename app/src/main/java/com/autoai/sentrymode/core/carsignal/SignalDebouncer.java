package com.autoai.sentrymode.core.carsignal;

import android.os.Handler;

import com.autoai.sentrymode.utils.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * 车身信号去抖器
 * <p>
 * 目的: 防止车身信号抖动导致频繁触发状态机事件
 * <p>
 * 工作原理:
 * 1. 当信号变化时,不立即触发回调
 * 2. 延迟 DEBOUNCE_DELAY 后再触发
 * 3. 如果延迟期间信号再次变化,取消前一次,重新计时
 * <p>
 * 适用场景:
 * - 设防/解防信号 (BCM 可能有抖动)
 * - 点火信号
 * - P档信号
 *
 * @author ICC Team
 * @version 1.0
 */
public class SignalDebouncer {
    private static final String TAG = "SignalDebouncer";

    // 默认去抖延迟 500ms
    private static final long DEFAULT_DEBOUNCE_DELAY = 500;

    private final Handler handler;
    private final long debounceDelay;

    // 记录每个信号的待执行任务
    private final Map<String, Runnable> pendingActions = new HashMap<>();

    public SignalDebouncer(Handler handler) {
        this(handler, DEFAULT_DEBOUNCE_DELAY);
    }

    public SignalDebouncer(Handler handler, long debounceDelayMs) {
        this.handler = handler;
        this.debounceDelay = debounceDelayMs;
    }

    /**
     * 去抖执行
     *
     * @param signalKey 信号唯一标识 (例如: "anti_theft", "ignition")
     * @param action    要执行的动作
     */
    public void debounce(String signalKey, Runnable action) {
        // 1. 取消之前的待执行任务
        cancelPending(signalKey);

        // 2. 包装新任务
        Runnable wrappedAction = () -> {
            Logger.d(TAG, "Execute debounced action for: " + signalKey);
            action.run();
            pendingActions.remove(signalKey);
        };

        // 3. 保存并延迟执行
        pendingActions.put(signalKey, wrappedAction);
        handler.postDelayed(wrappedAction, debounceDelay);

        Logger.d(TAG, "Debounce scheduled for: " + signalKey + " (delay=" + debounceDelay + "ms)");
    }

    /**
     * 立即执行 (跳过去抖,用于紧急事件)
     *
     * @param signalKey 信号唯一标识
     * @param action    要执行的动作
     */
    public void executeImmediately(String signalKey, Runnable action) {
        Logger.d(TAG, "Execute immediately for: " + signalKey);
        cancelPending(signalKey);
        action.run();
    }

    /**
     * 取消指定信号的待执行任务
     *
     * @param signalKey 信号唯一标识
     */
    public void cancelPending(String signalKey) {
        Runnable pending = pendingActions.remove(signalKey);
        if (pending != null) {
            handler.removeCallbacks(pending);
            Logger.d(TAG, "Cancel pending action for: " + signalKey);
        }
    }

    /**
     * 取消所有待执行任务
     */
    public void cancelAll() {
        Logger.d(TAG, "Cancel all pending actions");
        for (Runnable action : pendingActions.values()) {
            handler.removeCallbacks(action);
        }
        pendingActions.clear();
    }

    /**
     * 检查指定信号是否有待执行任务
     *
     * @param signalKey 信号唯一标识
     * @return true 如果有待执行任务
     */
    public boolean hasPending(String signalKey) {
        return pendingActions.containsKey(signalKey);
    }
}