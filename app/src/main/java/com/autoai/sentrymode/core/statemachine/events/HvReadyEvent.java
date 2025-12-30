package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 高压就绪事件
 * <p>
 * 触发时机:
 * - PowerManager 成功上高压后触发
 * - 表示系统已准备好启动视频和算法模块
 * <p>
 * 用途:
 * - 在 SideEffectExecutor 中监听此事件
 * - 触发后启动 VideoManager 和 AlgoController
 *
 * @author ICC Team
 * @version 1.0
 */
public class HvReadyEvent extends SentryEvent {

    public HvReadyEvent() {
        super(EventSource.SYSTEM);
    }

    @Override
    public String getEventName() {
        return "HvReadyEvent";
    }
}
