package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 风险检测事件
 * 由算法 SDK (APA/IMU) 触发
 */
public class RiskDetectedEvent extends SentryEvent {
    public enum RiskLevel {
        LOW,    // 低风险 (APL)
        HIGH    // 高风险 (APH)
    }

    private final RiskLevel level;
    private final String algorithmType;  // APA/IMU
    private final String eventId;

    public RiskDetectedEvent(RiskLevel level, String algorithmType, String eventId) {
        super(EventSource.ALGORITHM);
        this.level = level;
        this.algorithmType = algorithmType;
        this.eventId = eventId;
    }

    public RiskLevel getLevel() {
        return level;
    }

    public String getAlgorithmType() {
        return algorithmType;
    }

    public String getEventId() {
        return eventId;
    }

    @Override
    public String getEventName() {
        return "RiskDetectedEvent: " + level + " from " + algorithmType + " (id=" + eventId + ")";
    }
}
