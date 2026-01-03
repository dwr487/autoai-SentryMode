package com.autoai.sentrymode.core.config;

/**
 * 哨兵模式配置类
 * <p>
 * 定义系统级别的配置参数和策略选项
 *
 * @author ICC Team
 * @version 1.0
 */
public class Config {

    /**
     * 暂停状态省电模式
     * <p>
     * true: 断开高压,完全停止 (省电但恢复慢,需要30秒重新上高压+初始化)
     * false: 保持高压,仅暂停录制 (快速恢复但15分钟内持续耗电)
     * <p>
     * 推荐: false (快速恢复策略)
     * 适用场景: 用户解锁取物后在15分钟内重新锁车,立即恢复录制
     */
    public static final boolean PAUSED_POWER_SAVING_MODE = false;

    // 可扩展其他配置项...
    // public static final int MAX_VIDEO_DURATION_MINUTES = 120;
    // public static final int ALARM_COOLDOWN_SECONDS = 15;
}