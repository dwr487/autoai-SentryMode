package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 暂停超时事件 (15min)
 * PAUSED 状态等待 15 分钟后触发
 */
public class PauseTimeoutEvent extends SentryEvent {
    public PauseTimeoutEvent() {
        super(EventSource.SCHEDULER);
    }

    @Override
    public String getEventName() {
        return "PauseTimeoutEvent";
    }
}
