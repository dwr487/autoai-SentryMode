package com.autoai.sentrymode.core.network;

import android.os.Handler;
import android.os.Looper;

import com.autoai.sentrymode.core.network.callback.NetworkCallback;
import com.autoai.sentrymode.core.network.models.EventReport;
import com.autoai.sentrymode.core.network.models.SentryEventType;
import com.autoai.sentrymode.core.statemachine.SentryEvent;
import com.autoai.sentrymode.core.statemachine.SentryState;
import com.autoai.sentrymode.core.statemachine.events.*;
import com.autoai.sentrymode.utils.Logger;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 事件上报管理器
 *
 * ICC 架构设计:
 * - 将状态机事件转换为云端上报事件
 * - 提供统一的事件上报接口
 * - 处理重试和失败
 * - 缓存上下文信息 (SOC, 当前状态等)
 *
 * 职责:
 * 1. 状态变化事件上报 (状态转换)
 * 2. 风险检测事件上报 (低优先级/高优先级)
 * 3. 系统故障事件上报 (SOC过低、高压超时等)
 * 4. 用户操作事件上报 (启动/停止/预约)
 * 5. 视频相关事件上报 (上传成功/失败)
 */
public class EventReporter {
    private static final String TAG = "EventReporter";

    private final CloudAdapter cloudAdapter;
    private final ExecutorService reportExecutor;
    private final Handler mainHandler;

    // 上下文信息缓存
    private SentryState currentState = SentryState.INIT;
    private int currentSoc = 100;

    // 重试配置
    private static final int MAX_RETRY_COUNT = 3;
    private static final int RETRY_DELAY_MS = 5000; // 5秒

    public EventReporter(CloudAdapter cloudAdapter) {
        this.cloudAdapter = cloudAdapter;
        this.reportExecutor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    // ==================== 状态上下文管理 ====================

    /**
     * 更新当前状态 (由SideEffectExecutor调用)
     */
    public void updateCurrentState(SentryState state) {
        this.currentState = state;
    }

    /**
     * 更新当前SOC (由CarSignalManager调用)
     */
    public void updateCurrentSoc(int soc) {
        this.currentSoc = soc;
    }

    // ==================== 状态变化事件上报 ====================

    /**
     * 上报状态变化事件
     *
     * @param fromState 从哪个状态
     * @param toState   到哪个状态
     * @param triggerEvent 触发事件
     */
    public void reportStateChange(SentryState fromState, SentryState toState,
                                  SentryEvent triggerEvent) {
        String eventType = mapStateChangeToEventType(fromState, toState, triggerEvent);
        if (eventType == null) {
            Logger.d(TAG, "Skip state change report: " + fromState + " -> " + toState);
            return;
        }

        EventReport.Params params = new EventReport.Params()
                .setStateFrom(fromState.name())
                .setStateTo(toState.name())
                .setTriggerSource(triggerEvent.getSource().name())
                .setSoc(currentSoc);

        // 特殊处理预约触发
        if (triggerEvent instanceof ScheduleTriggeredEvent) {
            ScheduleTriggeredEvent scheduleEvent = (ScheduleTriggeredEvent) triggerEvent;
            params.setScheduleId(scheduleEvent.getScheduleId());
        }

        reportEventWithRetry(eventType, params, 0);
        Logger.i(TAG, "Report state change: " + eventType + ", " + fromState + " -> " + toState);
    }

    /**
     * 映射状态变化到事件类型
     */
    private String mapStateChangeToEventType(SentryState from, SentryState to,
                                             SentryEvent triggerEvent) {
        // INACTIVE -> PRE_ARMED: 启动
        if (from == SentryState.INACTIVE && to == SentryState.PRE_ARMED) {
            if (triggerEvent instanceof UserStartEvent) {
                UserStartEvent userEvent = (UserStartEvent) triggerEvent;
                return userEvent.isRemote()
                    ? SentryEventType.USER_START_REMOTE
                    : SentryEventType.USER_START_LOCAL;
            } else if (triggerEvent instanceof ArmedEvent) {
                return SentryEventType.VEHICLE_ARMED;
            }
            return SentryEventType.SENTRY_STARTED;
        }

        // PRE_ARMED -> ACTIVE: 激活
        if (from == SentryState.PRE_ARMED && to == SentryState.ACTIVE) {
            return SentryEventType.SENTRY_ACTIVATED;
        }

        // INACTIVE -> ACTIVE: 预约直接激活
        if (from == SentryState.INACTIVE && to == SentryState.ACTIVE) {
            return SentryEventType.SCHEDULE_TRIGGERED;
        }

        // ACTIVE -> PAUSED: 暂停
        if (from == SentryState.ACTIVE && to == SentryState.PAUSED) {
            return SentryEventType.SENTRY_PAUSED;
        }

        // PAUSED -> ACTIVE: 恢复
        if (from == SentryState.PAUSED && to == SentryState.ACTIVE) {
            return SentryEventType.SENTRY_RESUMED;
        }

        // 任意状态 -> INACTIVE: 停止
        if (to == SentryState.INACTIVE) {
            if (triggerEvent instanceof UserStopEvent) {
                return SentryEventType.USER_STOP;
            } else if (triggerEvent instanceof DisarmedEvent) {
                DisarmedEvent disarmedEvent = (DisarmedEvent) triggerEvent;
                if (disarmedEvent.isIgnitionOn()) {
                    return SentryEventType.IGNITION_ON;
                } else {
                    return SentryEventType.VEHICLE_DISARMED;
                }
            } else if (triggerEvent instanceof SystemFaultEvent) {
                return SentryEventType.SYSTEM_FAULT;
            } else if (triggerEvent instanceof HvTimeoutEvent) {
                return SentryEventType.HV_TIMEOUT;
            } else if (triggerEvent instanceof GearChangedEvent) {
                return SentryEventType.GEAR_ABNORMAL;
            }
            return SentryEventType.SENTRY_STOPPED;
        }

        // PRE_ARMED -> INACTIVE: 预开启失败
        if (from == SentryState.PRE_ARMED && to == SentryState.INACTIVE) {
            return SentryEventType.PRE_ARMED_FAILED;
        }

        return null; // 不需要上报的状态转换
    }

    // ==================== 风险检测事件上报 ====================

    /**
     * 上报风险检测事件
     *
     * @param riskEvent 风险事件
     * @param alarmLevel 报警等级
     * @param videoPath 视频路径 (高优先级需要)
     */
    public void reportRiskDetected(RiskDetectedEvent riskEvent, int alarmLevel, String videoPath) {
        String eventType = (alarmLevel == 2)
            ? SentryEventType.RISK_HIGH_PRIORITY
            : SentryEventType.RISK_LOW_PRIORITY;

        EventReport.Params params = new EventReport.Params()
                .setAlarmLevel(alarmLevel)
                .setRiskType(riskEvent.getRiskType())
                .setRiskLevel(riskEvent.getLevel().name())
                .setEventId(riskEvent.getEventId())
                .setSoc(currentSoc);

        // 高优先级需要上传视频
        if (alarmLevel == 2 && videoPath != null) {
            Logger.i(TAG, "Report high priority risk with video: " + videoPath);
            reportHighPriorityEventWithVideo(eventType, videoPath, params);
        } else {
            Logger.i(TAG, "Report low priority risk: " + eventType);
            reportEventWithRetry(eventType, params, 0);
        }
    }

    /**
     * 上报报警等级升级事件
     */
    public void reportAlarmUpgraded(long eventId, String videoPath) {
        EventReport.Params params = new EventReport.Params()
                .setAlarmLevel(2)
                .setEventId(eventId)
                .setSoc(currentSoc);

        Logger.i(TAG, "Report alarm upgraded with video: " + videoPath);
        reportHighPriorityEventWithVideo(SentryEventType.ALARM_UPGRADED, videoPath, params);
    }

    /**
     * 上报高优先级事件并上传视频
     */
    private void reportHighPriorityEventWithVideo(String eventType, String videoPath,
                                                   EventReport.Params params) {
        cloudAdapter.handleHighPriorityEvent(eventType, videoPath,
                new NetworkCallback<EventReport.Response>() {
                    @Override
                    public void onSuccess(EventReport.Response response) {
                        Logger.i(TAG, "High priority event reported: " + eventType
                                + ", response: " + response.getMsg());
                    }

                    @Override
                    public void onFailure(String error) {
                        Logger.e(TAG, "High priority event report failed: " + eventType
                                + ", error: " + error);
                        // 高优先级失败后重试 (仅事件,不重传视频)
                        reportEventWithRetry(eventType, params, 0);
                    }
                });
    }

    // ==================== 系统故障事件上报 ====================

    /**
     * 上报系统故障
     *
     * @param faultEvent 故障事件
     */
    public void reportSystemFault(SystemFaultEvent faultEvent) {
        EventReport.Params params = new EventReport.Params()
                .setErrorReason(faultEvent.getReason())
                .setSoc(currentSoc);

        reportEventWithRetry(SentryEventType.SYSTEM_FAULT, params, 0);
        Logger.i(TAG, "Report system fault: " + faultEvent.getReason());
    }

    /**
     * 上报高压超时
     */
    public void reportHvTimeout() {
        EventReport.Params params = new EventReport.Params()
                .setErrorReason("High voltage timeout (30s)")
                .setSoc(currentSoc);

        reportEventWithRetry(SentryEventType.HV_TIMEOUT, params, 0);
        Logger.w(TAG, "Report HV timeout");
    }

    /**
     * 上报SOC过低
     */
    public void reportSocLow(int soc) {
        EventReport.Params params = new EventReport.Params()
                .setSoc(soc)
                .setErrorReason("SOC too low: " + soc + "%");

        reportEventWithRetry(SentryEventType.SOC_LOW, params, 0);
        Logger.w(TAG, "Report SOC low: " + soc + "%");
    }

    /**
     * 上报磁盘已满
     */
    public void reportDiskFull() {
        cloudAdapter.reportDiskFull(new NetworkCallback<EventReport.Response>() {
            @Override
            public void onSuccess(EventReport.Response response) {
                Logger.i(TAG, "Disk full reported");
            }

            @Override
            public void onFailure(String error) {
                Logger.e(TAG, "Report disk full failed: " + error);
            }
        });
    }

    /**
     * 上报存储配额警告
     */
    public void reportStorageWarning(long freeSpace, long totalSpace) {
        EventReport.Params params = new EventReport.Params()
                .setErrorReason("Storage low: " + freeSpace + "/" + totalSpace);

        reportEventWithRetry(SentryEventType.STORAGE_WARNING, params, 0);
        Logger.w(TAG, "Report storage warning");
    }

    // ==================== 视频相关事件上报 ====================

    /**
     * 上报视频录制开始
     */
    public void reportVideoRecordingStarted() {
        EventReport.Params params = new EventReport.Params()
                .setSoc(currentSoc);

        reportEventWithRetry(SentryEventType.VIDEO_RECORDING_STARTED, params, 0);
        Logger.d(TAG, "Report video recording started");
    }

    /**
     * 上报视频录制停止
     */
    public void reportVideoRecordingStopped() {
        EventReport.Params params = new EventReport.Params()
                .setSoc(currentSoc);

        reportEventWithRetry(SentryEventType.VIDEO_RECORDING_STOPPED, params, 0);
        Logger.d(TAG, "Report video recording stopped");
    }

    /**
     * 上报视频片段生成
     */
    public void reportVideoSegmentGenerated(String videoPath, long eventId) {
        EventReport.Params params = new EventReport.Params()
                .setVideoPath(videoPath)
                .setEventId(eventId)
                .setSoc(currentSoc);

        reportEventWithRetry(SentryEventType.VIDEO_SEGMENT_GENERATED, params, 0);
        Logger.d(TAG, "Report video segment generated: " + videoPath);
    }

    /**
     * 上报视频上传成功
     */
    public void reportVideoUploadSuccess(String videoUrl, String videoPath) {
        EventReport.Params params = new EventReport.Params()
                .setVideoUrl(videoUrl)
                .setVideoPath(videoPath);

        reportEventWithRetry(SentryEventType.VIDEO_UPLOAD_SUCCESS, params, 0);
        Logger.i(TAG, "Report video upload success: " + videoUrl);
    }

    /**
     * 上报视频上传失败
     */
    public void reportVideoUploadFailed(String videoPath, String error) {
        EventReport.Params params = new EventReport.Params()
                .setVideoPath(videoPath)
                .setErrorReason(error);

        reportEventWithRetry(SentryEventType.VIDEO_UPLOAD_FAILED, params, 0);
        Logger.e(TAG, "Report video upload failed: " + videoPath + ", " + error);
    }

    // ==================== 重试机制 ====================

    /**
     * 上报事件并支持重试
     *
     * @param eventType 事件类型
     * @param params    参数
     * @param retryCount 当前重试次数
     */
    private void reportEventWithRetry(String eventType, EventReport.Params params, int retryCount) {
        reportExecutor.execute(() -> {
            cloudAdapter.reportEvent(eventType, params, System.currentTimeMillis(),
                    new NetworkCallback<EventReport.Response>() {
                        @Override
                        public void onSuccess(EventReport.Response response) {
                            Logger.d(TAG, "Event reported: " + eventType
                                    + ", code=" + response.getCode()
                                    + ", msg=" + response.getMsg());
                        }

                        @Override
                        public void onFailure(String error) {
                            Logger.e(TAG, "Event report failed: " + eventType
                                    + ", error: " + error
                                    + ", retryCount: " + retryCount);

                            // 重试
                            if (retryCount < MAX_RETRY_COUNT) {
                                mainHandler.postDelayed(() -> {
                                    Logger.d(TAG, "Retry event report: " + eventType
                                            + ", retry=" + (retryCount + 1));
                                    reportEventWithRetry(eventType, params, retryCount + 1);
                                }, RETRY_DELAY_MS);
                            } else {
                                Logger.e(TAG, "Event report failed after " + MAX_RETRY_COUNT
                                        + " retries: " + eventType);
                                // TODO: 持久化到本地队列,等待网络恢复后重试
                            }
                        }
                    });
        });
    }

    // ==================== 生命周期管理 ====================

    /**
     * 释放资源
     */
    public void shutdown() {
        Logger.d(TAG, "shutdown");
        reportExecutor.shutdown();
    }
}
