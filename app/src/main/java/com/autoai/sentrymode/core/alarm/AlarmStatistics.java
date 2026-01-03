package com.autoai.sentrymode.core.alarm;

/**
 * 报警统计数据
 * <p>
 * 用于UI展示和数据上报
 *
 * @author ICC Team
 * @version 1.0
 */
public class AlarmStatistics {
    private final int level1Count;
    private final int level2Count;
    private final long sessionStartTime;
    private final boolean isRecording;
    private final AlarmCounterManager.AlarmLevel currentLevel;

    /**
     * 构造函数
     *
     * @param level1Count      一级报警次数
     * @param level2Count      二级报警次数
     * @param sessionStartTime 会话开始时间
     * @param isRecording      是否正在录制
     * @param currentLevel     当前报警等级
     */
    public AlarmStatistics(
            int level1Count,
            int level2Count,
            long sessionStartTime,
            boolean isRecording,
            AlarmCounterManager.AlarmLevel currentLevel) {
        this.level1Count = level1Count;
        this.level2Count = level2Count;
        this.sessionStartTime = sessionStartTime;
        this.isRecording = isRecording;
        this.currentLevel = currentLevel;
    }

    /**
     * 获取一级报警次数
     *
     * @return 一级报警次数
     */
    public int getLevel1Count() {
        return level1Count;
    }

    /**
     * 获取二级报警次数
     *
     * @return 二级报警次数
     */
    public int getLevel2Count() {
        return level2Count;
    }

    /**
     * 获取总报警次数
     *
     * @return 总报警次数
     */
    public int getTotalCount() {
        return level1Count + level2Count;
    }

    /**
     * 获取会话开始时间
     *
     * @return 会话开始时间戳
     */
    public long getSessionStartTime() {
        return sessionStartTime;
    }

    /**
     * 是否正在录制
     *
     * @return true=正在录制
     */
    public boolean isRecording() {
        return isRecording;
    }

    /**
     * 获取当前报警等级
     *
     * @return 当前报警等级
     */
    public AlarmCounterManager.AlarmLevel getCurrentLevel() {
        return currentLevel;
    }

    /**
     * 获取会话持续时长 (毫秒)
     *
     * @return 会话持续时长
     */
    public long getSessionDuration() {
        return System.currentTimeMillis() - sessionStartTime;
    }

    @Override
    public String toString() {
        return "AlarmStatistics{" +
                "level1Count=" + level1Count +
                ", level2Count=" + level2Count +
                ", totalCount=" + getTotalCount() +
                ", sessionStartTime=" + sessionStartTime +
                ", isRecording=" + isRecording +
                ", currentLevel=" + currentLevel +
                '}';
    }
}
