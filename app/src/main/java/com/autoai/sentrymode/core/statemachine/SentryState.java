package com.autoai.sentrymode.core.statemachine;

/**
 * ICC 哨兵模式状态定义
 * 对应技术需求文档 4.1 节
 *
 * 状态流转:
 * INIT → INACTIVE → PRE_ARMED → ACTIVE → PAUSED → INACTIVE
 *                        ↓          ↓       ↓
 *                    INACTIVE   PAUSED  INACTIVE
 */
public enum SentryState {
    /**
     * 初始化状态
     * - 系统启动后的初始状态
     * - 资源初始化中
     */
    INIT(0x0, "初始化"),

    /**
     * 未激活状态
     * - 哨兵模式关闭
     * - 等待触发条件
     */
    INACTIVE(0x1, "未激活"),

    /**
     * 预开启状态 (设防延时)
     * - 检测到锁车设防信号
     * - 60 秒延时等待
     * - 条件检查中
     */
    PRE_ARMED(0x4, "预开启"),

    /**
     * 激活状态
     * - 哨兵模式运行中
     * - 视频录制
     * - 算法监控
     */
    ACTIVE(0x2, "激活"),

    /**
     * 暂停状态
     * - 解防但未点火
     * - 停止录像
     * - 15 分钟超时退出
     */
    PAUSED(0x3, "暂停");

    private final int code;
    private final String description;

    SentryState(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return name() + "(" + description + ")";
    }
}
