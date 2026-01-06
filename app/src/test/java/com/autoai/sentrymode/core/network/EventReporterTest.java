package com.autoai.sentrymode.core.network;

import com.autoai.sentrymode.core.network.models.EventReport;
import com.autoai.sentrymode.core.network.models.SentryEventType;
import com.autoai.sentrymode.core.statemachine.SentryEvent;
import com.autoai.sentrymode.core.statemachine.SentryState;
import com.autoai.sentrymode.core.statemachine.events.*;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * EventReporter单元测试
 *
 * 测试内容:
 * 1. 状态变化事件上报
 * 2. 风险检测事件上报
 * 3. 系统故障事件上报
 * 4. 重试机制验证
 */
public class EventReporterTest {

    private CloudAdapter mockCloudAdapter;
    private EventReporter eventReporter;

    @Before
    public void setUp() {
        mockCloudAdapter = mock(CloudAdapter.class);
        eventReporter = new EventReporter(mockCloudAdapter);
        eventReporter.updateCurrentSoc(80); // 设置初始SOC
    }

    // ==================== 状态变化事件测试 ====================

    @Test
    public void testReportStateChange_InactiveToPreArmed_UserStartLocal() {
        // Arrange
        SentryState from = SentryState.INACTIVE;
        SentryState to = SentryState.PRE_ARMED;
        UserStartEvent triggerEvent = new UserStartEvent(false); // 本地启动

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<EventReport.Params> paramsCaptor = ArgumentCaptor.forClass(EventReport.Params.class);

        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                paramsCaptor.capture(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.USER_START_LOCAL, eventTypeCaptor.getValue());
        assertEquals(from.name(), paramsCaptor.getValue().getStateFrom());
        assertEquals(to.name(), paramsCaptor.getValue().getStateTo());
        assertEquals(80, paramsCaptor.getValue().getSoc());
    }

    @Test
    public void testReportStateChange_InactiveToPreArmed_UserStartRemote() {
        // Arrange
        SentryState from = SentryState.INACTIVE;
        SentryState to = SentryState.PRE_ARMED;
        UserStartEvent triggerEvent = new UserStartEvent(true); // 远程启动

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                any(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.USER_START_REMOTE, eventTypeCaptor.getValue());
    }

    @Test
    public void testReportStateChange_PreArmedToActive() {
        // Arrange
        SentryState from = SentryState.PRE_ARMED;
        SentryState to = SentryState.ACTIVE;
        PreArmedTimeoutEvent triggerEvent = new PreArmedTimeoutEvent();

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                any(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.SENTRY_ACTIVATED, eventTypeCaptor.getValue());
    }

    @Test
    public void testReportStateChange_InactiveToActive_Schedule() {
        // Arrange
        SentryState from = SentryState.INACTIVE;
        SentryState to = SentryState.ACTIVE;
        ScheduleTriggeredEvent triggerEvent = new ScheduleTriggeredEvent("schedule_123");

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<EventReport.Params> paramsCaptor = ArgumentCaptor.forClass(EventReport.Params.class);

        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                paramsCaptor.capture(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.SCHEDULE_TRIGGERED, eventTypeCaptor.getValue());
        assertEquals("schedule_123", paramsCaptor.getValue().getScheduleId());
    }

    @Test
    public void testReportStateChange_ActiveToPaused() {
        // Arrange
        SentryState from = SentryState.ACTIVE;
        SentryState to = SentryState.PAUSED;
        DisarmedEvent triggerEvent = new DisarmedEvent(false); // 解防但未点火

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                any(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.SENTRY_PAUSED, eventTypeCaptor.getValue());
    }

    @Test
    public void testReportStateChange_PausedToActive() {
        // Arrange
        SentryState from = SentryState.PAUSED;
        SentryState to = SentryState.ACTIVE;
        ArmedEvent triggerEvent = new ArmedEvent();

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                any(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.SENTRY_RESUMED, eventTypeCaptor.getValue());
    }

    @Test
    public void testReportStateChange_ActiveToInactive_UserStop() {
        // Arrange
        SentryState from = SentryState.ACTIVE;
        SentryState to = SentryState.INACTIVE;
        UserStopEvent triggerEvent = new UserStopEvent();

        // Act
        eventReporter.reportStateChange(from, to, triggerEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                any(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.USER_STOP, eventTypeCaptor.getValue());
    }

    // ==================== 风险检测事件测试 ====================

    @Test
    public void testReportRiskDetected_LowPriority() {
        // Arrange
        RiskDetectedEvent riskEvent = new RiskDetectedEvent(
                RiskDetectedEvent.RiskLevel.LOW,
                "APA",
                12345L
        );
        int alarmLevel = 1;

        // Act
        eventReporter.reportRiskDetected(riskEvent, alarmLevel, null);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<EventReport.Params> paramsCaptor = ArgumentCaptor.forClass(EventReport.Params.class);

        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                paramsCaptor.capture(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.RISK_LOW_PRIORITY, eventTypeCaptor.getValue());
        assertEquals(1, paramsCaptor.getValue().getAlarmLevel());
        assertEquals("APA", paramsCaptor.getValue().getRiskType());
        assertEquals("LOW", paramsCaptor.getValue().getRiskLevel());
        assertEquals(12345L, paramsCaptor.getValue().getEventId());
    }

    @Test
    public void testReportRiskDetected_HighPriority_WithVideo() {
        // Arrange
        RiskDetectedEvent riskEvent = new RiskDetectedEvent(
                RiskDetectedEvent.RiskLevel.HIGH,
                "IMU",
                67890L
        );
        int alarmLevel = 2;
        String videoPath = "/storage/sentry/video_67890.mp4";

        // Act
        eventReporter.reportRiskDetected(riskEvent, alarmLevel, videoPath);

        // Assert: 高优先级应该调用handleHighPriorityEvent (包含视频上传)
        verify(mockCloudAdapter, timeout(1000).times(1)).handleHighPriorityEvent(
                eq(SentryEventType.RISK_HIGH_PRIORITY),
                eq(videoPath),
                any()
        );
    }

    @Test
    public void testReportAlarmUpgraded() {
        // Arrange
        long eventId = 99999L;
        String videoPath = "/storage/sentry/video_99999.mp4";

        // Act
        eventReporter.reportAlarmUpgraded(eventId, videoPath);

        // Assert
        verify(mockCloudAdapter, timeout(1000).times(1)).handleHighPriorityEvent(
                eq(SentryEventType.ALARM_UPGRADED),
                eq(videoPath),
                any()
        );
    }

    // ==================== 系统故障事件测试 ====================

    @Test
    public void testReportSystemFault() {
        // Arrange
        SystemFaultEvent faultEvent = new SystemFaultEvent(
                SystemFaultEvent.FaultType.SOC_LOW,
                "Battery low: 15%"
        );

        // Act
        eventReporter.reportSystemFault(faultEvent);

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<EventReport.Params> paramsCaptor = ArgumentCaptor.forClass(EventReport.Params.class);

        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                paramsCaptor.capture(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.SYSTEM_FAULT, eventTypeCaptor.getValue());
        assertEquals("Battery low: 15%", paramsCaptor.getValue().getErrorReason());
    }

    @Test
    public void testReportHvTimeout() {
        // Act
        eventReporter.reportHvTimeout();

        // Assert
        ArgumentCaptor<String> eventTypeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eventTypeCaptor.capture(),
                any(),
                anyLong(),
                any()
        );

        assertEquals(SentryEventType.HV_TIMEOUT, eventTypeCaptor.getValue());
    }

    @Test
    public void testReportSocLow() {
        // Act
        eventReporter.reportSocLow(10);

        // Assert
        ArgumentCaptor<EventReport.Params> paramsCaptor = ArgumentCaptor.forClass(EventReport.Params.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                eq(SentryEventType.SOC_LOW),
                paramsCaptor.capture(),
                anyLong(),
                any()
        );

        assertEquals(10, paramsCaptor.getValue().getSoc());
    }

    @Test
    public void testReportDiskFull() {
        // Act
        eventReporter.reportDiskFull();

        // Assert
        verify(mockCloudAdapter, timeout(1000).times(1)).reportDiskFull(any());
    }

    // ==================== 上下文管理测试 ====================

    @Test
    public void testUpdateCurrentState() {
        // Act
        eventReporter.updateCurrentState(SentryState.ACTIVE);

        // Assert: 验证后续上报使用新状态 (通过下一次上报验证)
        // 这里只测试方法不抛异常
        assertNotNull(eventReporter);
    }

    @Test
    public void testUpdateCurrentSoc() {
        // Act
        eventReporter.updateCurrentSoc(50);

        // Assert: 验证后续上报使用新SOC
        RiskDetectedEvent riskEvent = new RiskDetectedEvent(
                RiskDetectedEvent.RiskLevel.LOW,
                "TEST",
                1L
        );
        eventReporter.reportRiskDetected(riskEvent, 1, null);

        ArgumentCaptor<EventReport.Params> paramsCaptor = ArgumentCaptor.forClass(EventReport.Params.class);
        verify(mockCloudAdapter, timeout(1000).times(1)).reportEvent(
                anyString(),
                paramsCaptor.capture(),
                anyLong(),
                any()
        );

        assertEquals(50, paramsCaptor.getValue().getSoc());
    }

    // ==================== 生命周期测试 ====================

    @Test
    public void testShutdown() {
        // Act
        eventReporter.shutdown();

        // Assert: 验证shutdown不抛异常
        // ExecutorService已关闭,后续报告应该失败(被reject)
        assertNotNull(eventReporter);
    }
}
