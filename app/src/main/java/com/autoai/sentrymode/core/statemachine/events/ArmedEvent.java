package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 锁车设防事件
 * 触发条件: BCM 发送锁车设防信号
 */
public class ArmedEvent extends SentryEvent {
    public ArmedEvent() {
        super(EventSource.CAR_SIGNAL);
    }

    @Override
    public String getEventName() {
        return "ArmedEvent";
    }
}
