package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 用户手动开启哨兵事件
 */
public class UserStartEvent extends SentryEvent {
    private final boolean isRemote;

    public UserStartEvent(boolean isRemote) {
        super(isRemote ? EventSource.USER_REMOTE : EventSource.USER_LOCAL);
        this.isRemote = isRemote;
    }

    public boolean isRemote() {
        return isRemote;
    }

    @Override
    public String getEventName() {
        return "UserStartEvent(" + (isRemote ? "Remote" : "Local") + ")";
    }
}
