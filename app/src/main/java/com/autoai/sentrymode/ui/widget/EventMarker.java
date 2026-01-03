package com.autoai.sentrymode.ui.widget;

/**
 * 事件标记数据模型
 * <p>
 * 用于在视频播放器进度条上标注风险事件发生的时间点
 * <p>
 * 视觉规范:
 * - 低风险 (Lv1): 橙色标记 🟧
 * - 高风险 (Lv2): 红色标记 🟥
 *
 * @author ICC Team
 * @version 1.0
 */
public class EventMarker {
    /**
     * 事件发生时间戳 (相对于视频开始时间, 单位: 毫秒)
     */
    private final long timestamp;

    /**
     * 是否为高风险事件 (Lv2)
     */
    private final boolean isHighRisk;

    /**
     * 事件类型描述 (可选)
     */
    private final String eventType;

    /**
     * 事件ID (可选, 用于跳转)
     */
    private final String eventId;

    /**
     * 构造函数
     *
     * @param timestamp  事件时间戳 (ms)
     * @param isHighRisk 是否高风险
     */
    public EventMarker(long timestamp, boolean isHighRisk) {
        this(timestamp, isHighRisk, null, null);
    }

    /**
     * 完整构造函数
     *
     * @param timestamp  事件时间戳 (ms)
     * @param isHighRisk 是否高风险
     * @param eventType  事件类型
     * @param eventId    事件ID
     */
    public EventMarker(long timestamp, boolean isHighRisk, String eventType, String eventId) {
        this.timestamp = timestamp;
        this.isHighRisk = isHighRisk;
        this.eventType = eventType;
        this.eventId = eventId;
    }

    /**
     * 获取事件时间戳
     *
     * @return 时间戳 (ms)
     */
    public long getTimestamp() {
        return timestamp;
    }

    /**
     * 是否为高风险事件
     *
     * @return true=高风险(Lv2), false=低风险(Lv1)
     */
    public boolean isHighRisk() {
        return isHighRisk;
    }

    /**
     * 获取事件类型
     *
     * @return 事件类型描述
     */
    public String getEventType() {
        return eventType;
    }

    /**
     * 获取事件ID
     *
     * @return 事件ID
     */
    public String getEventId() {
        return eventId;
    }

    /**
     * 获取标记颜色
     *
     * @return 颜色值 (ARGB)
     */
    public int getMarkerColor() {
        return isHighRisk ? 0xFFFF0000 : 0xFFFFA500; // 红色 : 橙色
    }

    @Override
    public String toString() {
        return "EventMarker{" +
                "timestamp=" + timestamp +
                ", isHighRisk=" + isHighRisk +
                ", eventType='" + eventType + '\'' +
                ", eventId='" + eventId + '\'' +
                '}';
    }
}
