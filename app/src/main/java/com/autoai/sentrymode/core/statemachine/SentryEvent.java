package com.autoai.sentrymode.core.statemachine;

/**
 * 哨兵模式事件基类
 * 所有触发状态迁移的事件必须继承此类
 */
public abstract class SentryEvent {
    private final long timestamp;
    private final EventSource source;

    /**
     * 事件来源
     */
    public enum EventSource {
        CAR_SIGNAL,    // 车身信号 (BCM)
        SYSTEM,        // 系统事件 (OTA/电量)
        ALGORITHM,     // 算法 SDK
        SCHEDULER,     // 定时器
        USER_LOCAL,    // 用户本地操作
        USER_REMOTE    // 用户远程操作
    }

    protected SentryEvent(EventSource source) {
        this.timestamp = System.currentTimeMillis();
        this.source = source;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public EventSource getSource() {
        return source;
    }

    public abstract String getEventName();

    @Override
    public String toString() {
        return getEventName() + " [source=" + source + ", time=" + timestamp + "]";
    }
}
