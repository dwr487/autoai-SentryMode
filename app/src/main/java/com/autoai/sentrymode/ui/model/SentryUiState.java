package com.autoai.sentrymode.ui.model;

import com.autoai.sentrymode.core.statemachine.SentryState;

/**
 * UI 状态数据类
 * <p>
 * 封装所有UI需要展示的状态信息:
 * - 当前状态
 * - 录制状态
 * - 视频数量
 * - 存储使用量
 * - 最近事件时间
 * - 预开启倒计时
 * <p>
 * 不可变数据类,保证状态一致性
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentryUiState {
    /**
     * 当前哨兵模式状态
     */
    public final SentryState state;

    /**
     * 是否正在录制
     */
    public final boolean isRecording;

    /**
     * 视频数量
     */
    public final int videoCount;

    /**
     * 已用存储空间 (字节)
     */
    public final long storageUsed;

    /**
     * 最近事件时间 (格式: "MM-dd HH:mm")
     */
    public final String lastEventTime;

    /**
     * 预开启剩余秒数 (仅在 PRE_ARMED 状态有效)
     * <p>
     * 60 → 0,每秒递减
     */
    public final long preArmedCountdown;

    /**
     * 构造函数
     *
     * @param state              当前状态
     * @param isRecording        是否录制中
     * @param videoCount         视频数量
     * @param storageUsed        已用存储 (字节)
     * @param lastEventTime      最近事件时间
     * @param preArmedCountdown  预开启倒计时 (秒)
     */
    public SentryUiState(
            SentryState state,
            boolean isRecording,
            int videoCount,
            long storageUsed,
            String lastEventTime,
            long preArmedCountdown
    ) {
        this.state = state;
        this.isRecording = isRecording;
        this.videoCount = videoCount;
        this.storageUsed = storageUsed;
        this.lastEventTime = lastEventTime;
        this.preArmedCountdown = preArmedCountdown;
    }

    /**
     * 创建初始状态
     */
    public static SentryUiState createInitial() {
        return new SentryUiState(
                SentryState.INIT,
                false,
                0,
                0L,
                "",
                0L
        );
    }

    /**
     * 获取格式化存储大小
     *
     * @return 例如: "1.2 GB"
     */
    public String getFormattedStorage() {
        if (storageUsed < 1024) {
            return storageUsed + " B";
        } else if (storageUsed < 1024 * 1024) {
            return String.format("%.1f KB", storageUsed / 1024.0);
        } else if (storageUsed < 1024 * 1024 * 1024) {
            return String.format("%.1f MB", storageUsed / (1024.0 * 1024));
        } else {
            return String.format("%.2f GB", storageUsed / (1024.0 * 1024 * 1024));
        }
    }

    /**
     * 获取状态描述文本
     */
    public String getStateDescription() {
        switch (state) {
            case INIT:
                return "初始化中";
            case INACTIVE:
                return "未激活";
            case PRE_ARMED:
                return "预备中";
            case ACTIVE:
                return "监控中";
            case PAUSED:
                return "已暂停";
            default:
                return "未知状态";
        }
    }

    /**
     * 是否处于预开启状态
     */
    public boolean isPreArmed() {
        return state == SentryState.PRE_ARMED;
    }

    /**
     * 获取倒计时文本
     * <p>
     * 仅在 PRE_ARMED 状态下有效
     *
     * @return 例如: "哨兵模式将在 45 秒后激活"
     */
    public String getCountdownText() {
        if (isPreArmed() && preArmedCountdown > 0) {
            return "哨兵模式将在 " + preArmedCountdown + " 秒后激活";
        }
        return "";
    }

    @Override
    public String toString() {
        return "SentryUiState{" +
                "state=" + state +
                ", isRecording=" + isRecording +
                ", videoCount=" + videoCount +
                ", storageUsed=" + storageUsed +
                ", lastEventTime='" + lastEventTime + '\'' +
                ", preArmedCountdown=" + preArmedCountdown +
                '}';
    }
}
