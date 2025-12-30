package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 解防事件
 * 触发条件: BCM 发送解锁/开门信号
 */
public class DisarmedEvent extends SentryEvent {
    private final boolean ignitionOn;

    public DisarmedEvent(boolean ignitionOn) {
        super(EventSource.CAR_SIGNAL);
        this.ignitionOn = ignitionOn;
    }

    public boolean isIgnitionOn() {
        return ignitionOn;
    }

    @Override
    public String getEventName() {
        return "DisarmedEvent(ign=" + ignitionOn + ")";
    }
}
