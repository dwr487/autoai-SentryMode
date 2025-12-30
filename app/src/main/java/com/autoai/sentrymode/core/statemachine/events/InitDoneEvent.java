package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 初始化完成事件
 * Service onCreate 完成后触发
 */
public class InitDoneEvent extends SentryEvent {
    public InitDoneEvent() {
        super(EventSource.SYSTEM);
    }

    @Override
    public String getEventName() {
        return "InitDoneEvent";
    }
}
