package com.autoai.sentrymode.core.network.models;

/**
 * 哨兵模式事件类型定义
 *
 * 用于云端上报的事件类型，与状态机事件对应
 * 符合ICC架构规范
 */
public class SentryEventType {

    // ==================== 状态变化事件 ====================

    /**
     * 哨兵模式启动 (INACTIVE → PRE_ARMED)
     */
    public static final String SENTRY_STARTED = "sentry_started";

    /**
     * 哨兵模式激活 (PRE_ARMED → ACTIVE)
     */
    public static final String SENTRY_ACTIVATED = "sentry_activated";

    /**
     * 哨兵模式暂停 (ACTIVE → PAUSED)
     */
    public static final String SENTRY_PAUSED = "sentry_paused";

    /**
     * 哨兵模式恢复 (PAUSED → ACTIVE)
     */
    public static final String SENTRY_RESUMED = "sentry_resumed";

    /**
     * 哨兵模式停止 (任意状态 → INACTIVE)
     */
    public static final String SENTRY_STOPPED = "sentry_stopped";

    // ==================== 风险检测事件 ====================

    /**
     * 低优先级风险检测 (APL)
     * - 仅上报事件，不上传视频
     */
    public static final String RISK_LOW_PRIORITY = "risk_low_priority";

    /**
     * 高优先级风险检测 (APH)
     * - 上报事件 + 上传视频
     */
    public static final String RISK_HIGH_PRIORITY = "risk_high_priority";

    /**
     * 报警等级升级
     * - 从低优先级升级到高优先级
     */
    public static final String ALARM_UPGRADED = "alarm_upgraded";

    // ==================== 系统事件 ====================

    /**
     * 系统故障
     * - SOC过低、档位异常等
     */
    public static final String SYSTEM_FAULT = "system_fault";

    /**
     * 高压超时
     * - 30秒内未上高压成功
     */
    public static final String HV_TIMEOUT = "hv_timeout";

    /**
     * 磁盘已满
     */
    public static final String DISK_FULL = "disk_full";

    /**
     * 存储配额警告
     * - 存储空间不足警告
     */
    public static final String STORAGE_WARNING = "storage_warning";

    /**
     * 预开启条件检查失败
     */
    public static final String PRE_ARMED_FAILED = "pre_armed_failed";

    // ==================== 用户操作事件 ====================

    /**
     * 用户本地开启
     */
    public static final String USER_START_LOCAL = "user_start_local";

    /**
     * 用户远程开启
     */
    public static final String USER_START_REMOTE = "user_start_remote";

    /**
     * 用户手动停止
     */
    public static final String USER_STOP = "user_stop";

    /**
     * 预约触发
     */
    public static final String SCHEDULE_TRIGGERED = "schedule_triggered";

    // ==================== 视频相关事件 ====================

    /**
     * 视频录制开始
     */
    public static final String VIDEO_RECORDING_STARTED = "video_recording_started";

    /**
     * 视频录制停止
     */
    public static final String VIDEO_RECORDING_STOPPED = "video_recording_stopped";

    /**
     * 视频片段生成
     */
    public static final String VIDEO_SEGMENT_GENERATED = "video_segment_generated";

    /**
     * 视频上传成功
     */
    public static final String VIDEO_UPLOAD_SUCCESS = "video_upload_success";

    /**
     * 视频上传失败
     */
    public static final String VIDEO_UPLOAD_FAILED = "video_upload_failed";

    // ==================== 车身信号事件 ====================

    /**
     * 锁车设防
     */
    public static final String VEHICLE_ARMED = "vehicle_armed";

    /**
     * 车门解防
     */
    public static final String VEHICLE_DISARMED = "vehicle_disarmed";

    /**
     * 点火启动
     */
    public static final String IGNITION_ON = "ignition_on";

    /**
     * SOC过低
     */
    public static final String SOC_LOW = "soc_low";

    /**
     * 档位异常 (非P档)
     */
    public static final String GEAR_ABNORMAL = "gear_abnormal";

    // ==================== 辅助方法 ====================

    /**
     * 判断是否为高优先级事件（需要上传视频）
     */
    public static boolean isHighPriorityEvent(String eventType) {
        return RISK_HIGH_PRIORITY.equals(eventType)
            || ALARM_UPGRADED.equals(eventType);
    }

    /**
     * 判断是否为状态变化事件
     */
    public static boolean isStateChangeEvent(String eventType) {
        return SENTRY_STARTED.equals(eventType)
            || SENTRY_ACTIVATED.equals(eventType)
            || SENTRY_PAUSED.equals(eventType)
            || SENTRY_RESUMED.equals(eventType)
            || SENTRY_STOPPED.equals(eventType);
    }

    /**
     * 判断是否为风险检测事件
     */
    public static boolean isRiskEvent(String eventType) {
        return RISK_LOW_PRIORITY.equals(eventType)
            || RISK_HIGH_PRIORITY.equals(eventType)
            || ALARM_UPGRADED.equals(eventType);
    }

    /**
     * 判断是否为系统故障事件
     */
    public static boolean isSystemFaultEvent(String eventType) {
        return SYSTEM_FAULT.equals(eventType)
            || HV_TIMEOUT.equals(eventType)
            || DISK_FULL.equals(eventType)
            || PRE_ARMED_FAILED.equals(eventType);
    }
}
