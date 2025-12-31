package com.autoai.sentrymode.core.statemachine.events;

import androidx.annotation.NonNull;

import com.autoai.sentrymode.core.schedule.ScheduleConfig;
import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 预约触发事件
 * <p>
 * 当预约时间到达时触发此事件, 状态机应转换到 ACTIVE 状态
 *
 * @author ICC Team
 * @version 1.0
 */
public class ScheduleTriggeredEvent extends SentryEvent {
    private final ScheduleConfig config;
    private final String scheduleId;

    public ScheduleTriggeredEvent(ScheduleConfig config) {
        super(EventSource.SCHEDULER);
        this.config = config;
        this.scheduleId = config != null ? config.getId() : "unknown";
    }

    public ScheduleTriggeredEvent(String scheduleId) {
        super(EventSource.SCHEDULER);
        this.config = null;
        this.scheduleId = scheduleId;
    }

    public ScheduleConfig getConfig() {
        return config;
    }

    public String getScheduleId() {
        return scheduleId;
    }

    @Override
    public String getEventName() {
        return "ScheduleTriggered";
    }

    @NonNull
    @Override
    public String toString() {
        return "ScheduleTriggeredEvent{" +
                "scheduleId='" + scheduleId + '\'' +
                ", source=" + getSource() +
                ", timestamp=" + getTimestamp() +
                '}';
    }
}
