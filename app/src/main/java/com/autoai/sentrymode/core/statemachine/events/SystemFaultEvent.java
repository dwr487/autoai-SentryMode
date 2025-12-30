package com.autoai.sentrymode.core.statemachine.events;

import com.autoai.sentrymode.core.statemachine.SentryEvent;

/**
 * 系统故障事件 (异常优先级最高)
 * 可在任意状态触发,强制迁移到 INACTIVE
 */
public class SystemFaultEvent extends SentryEvent {
    public enum FaultType {
        OTA_RUNNING,        // OTA 进行中
        SOC_LOW,            // 电量不足
        STORAGE_ERROR,      // 存储异常
        SENSITIVE_REGION,   // 敏感区域
        VIDEO_ERROR,        // 视频异常
        WATERMARK_ERROR,    // 水印异常
        SYSTEM_ERROR        // 其他系统错误
    }

    private final FaultType faultType;
    private final String description;

    public SystemFaultEvent(FaultType faultType, String description) {
        super(EventSource.SYSTEM);
        this.faultType = faultType;
        this.description = description;
    }

    public FaultType getFaultType() {
        return faultType;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String getEventName() {
        return "SystemFaultEvent: " + faultType + " - " + description;
    }
}
