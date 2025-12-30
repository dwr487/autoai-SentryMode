package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 用户手动停止哨兵事件
 */
public class UserStopEvent extends SentryEvent {
    private final boolean isRemote;

    public UserStopEvent(boolean isRemote) {
        super(isRemote ? EventSource.USER_REMOTE : EventSource.USER_LOCAL);
        this.isRemote = isRemote;
    }

    public boolean isRemote() {
        return isRemote;
    }

    @Override
    public String getEventName() {
        return "UserStopEvent(" + (isRemote ? "Remote" : "Local") + ")";
    }
}
