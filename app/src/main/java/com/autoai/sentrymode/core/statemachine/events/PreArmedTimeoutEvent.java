package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 设防延时超时事件 (60s)
 * PRE_ARMED 状态等待 60 秒后触发
 */
public class PreArmedTimeoutEvent extends SentryEvent {
    public PreArmedTimeoutEvent() {
        super(EventSource.SCHEDULER);
    }

    @Override
    public String getEventName() {
        return "PreArmedTimeoutEvent";
    }
}
