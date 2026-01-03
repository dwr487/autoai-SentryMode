package com.autoai.sentrymode.core.alarm;

import android.content.Context;
import android.content.SharedPreferences;

import com.autoai.sentrymode.utils.Logger;

/**
 * 报警计数器管理器
 * <p>
 * 职责:
 * 1. 实现15秒防抖规则
 * 2. 处理报警等级升级/降级
 * 3. 统计报警次数并持久化
 * 4. 管理连续报警视频拼接
 * <p>
 * 报警计数规则:
 * 1. 独立一级/二级报警 → 次数+1
 * 2. 一级报警后15秒内再次触发一级 → 不增加
 * 3. 一级报警后15秒内触发二级 → 次数+1, 视频转二级
 * 4. 二级报警后15秒内触发一级/二级 → 不增加
 * <p>
 * 视频时长规则:
 * - 同类型报警: 单段最长2分钟
 * - 不同类型连续报警: 单段最长4分钟
 * - 覆盖范围: (第一次报警前15秒 + 连续报警时长 + 最后一次报警后15秒)
 *
 * @author ICC Team
 * @version 1.0
 */
public class AlarmCounterManager {
    private static final String TAG = "AlarmCounterManager";

    // 防抖时间间隔: 15秒
    private static final long DEBOUNCE_INTERVAL_MS = 15000;

    // 视频时长限制
    private static final long MAX_SAME_TYPE_DURATION = 120_000;  // 同类型报警: 2分钟
    private static final long MAX_MIXED_TYPE_DURATION = 240_000; // 混合类型报警: 4分钟

    // SharedPreferences keys
    private static final String PREF_NAME = "sentry_alarm_counter";
    private static final String KEY_TOTAL_LEVEL_1 = "total_level_1_count";
    private static final String KEY_TOTAL_LEVEL_2 = "total_level_2_count";
    private static final String KEY_SESSION_START = "session_start_time";

    /**
     * 报警等级
     */
    public enum AlarmLevel {
        NONE(0),      // 无报警
        LEVEL_1(1),   // 低风险 (屏幕亮)
        LEVEL_2(2);   // 高风险 (屏幕亮+双闪)

        public final int value;

        AlarmLevel(int value) {
            this.value = value;
        }

        public static AlarmLevel fromValue(int value) {
            for (AlarmLevel level : values()) {
                if (level.value == value) {
                    return level;
                }
            }
            return NONE;
        }
    }

    /**
     * 报警动作
     */
    public enum AlarmAction {
        NEW_ALARM,          // 新报警,计数+1
        IGNORE,             // 忽略,不计数
        UPGRADE_AND_COUNT,  // 升级并计数+1
        EXTEND_VIDEO        // 延长当前视频
    }

    /**
     * 当前报警状态
     */
    private static class AlarmState {
        AlarmLevel level = AlarmLevel.NONE;
        long firstAlarmTime = 0;
        long lastAlarmTime = 0;
        int consecutiveCount = 0;
        boolean isRecording = false;
        boolean isMixedType = false; // 是否混合类型报警
    }

    private final AlarmState state = new AlarmState();
    private final SharedPreferences preferences;

    // 持久化统计
    private int totalLevel1Count = 0;
    private int totalLevel2Count = 0;
    private long sessionStartTime = 0;

    /**
     * 构造函数
     *
     * @param context Android上下文
     */
    public AlarmCounterManager(Context context) {
        this.preferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        loadStatistics();
        Logger.i(TAG, "AlarmCounterManager initialized: L1=" + totalLevel1Count +
                ", L2=" + totalLevel2Count);
    }

    /**
     * 处理新报警
     *
     * @param newLevel 报警等级
     * @return 应执行的动作
     */
    public synchronized AlarmAction processAlarm(AlarmLevel newLevel) {
        if (newLevel == null || newLevel == AlarmLevel.NONE) {
            Logger.w(TAG, "Invalid alarm level: " + newLevel);
            return AlarmAction.IGNORE;
        }

        long now = System.currentTimeMillis();
        long timeSinceLastAlarm = now - state.lastAlarmTime;

        Logger.d(TAG, "Process alarm: newLevel=" + newLevel +
                ", currentLevel=" + state.level +
                ", timeSinceLastAlarm=" + timeSinceLastAlarm + "ms");

        // 场景1: 首次报警
        if (state.level == AlarmLevel.NONE) {
            return startNewAlarm(newLevel, now);
        }

        // 场景2: 15秒内的连续报警
        if (timeSinceLastAlarm < DEBOUNCE_INTERVAL_MS) {
            return handleConsecutiveAlarm(newLevel, now);
        }

        // 场景3: 15秒后的新报警 (上一个报警已结束)
        return startNewAlarm(newLevel, now);
    }

    /**
     * 开始新报警
     */
    private AlarmAction startNewAlarm(AlarmLevel level, long now) {
        state.level = level;
        state.firstAlarmTime = now;
        state.lastAlarmTime = now;
        state.consecutiveCount = 1;
        state.isRecording = true;
        state.isMixedType = false;

        // 计数+1
        incrementCounter(level);

        Logger.i(TAG, "新报警: " + level + ", 总计: L1=" +
                totalLevel1Count + ", L2=" + totalLevel2Count);

        return AlarmAction.NEW_ALARM;
    }

    /**
     * 处理连续报警 (15秒内)
     */
    private AlarmAction handleConsecutiveAlarm(AlarmLevel newLevel, long now) {
        AlarmLevel currentLevel = state.level;

        // 规则1: 一级报警后15秒内再次触发一级 → 不增加,延长视频
        if (currentLevel == AlarmLevel.LEVEL_1 && newLevel == AlarmLevel.LEVEL_1) {
            state.lastAlarmTime = now;
            state.consecutiveCount++;
            Logger.i(TAG, "一级报警防抖,忽略 (连续" + state.consecutiveCount + "次)");
            return AlarmAction.EXTEND_VIDEO;
        }

        // 规则2: 一级报警后15秒内触发二级 → 次数+1, 视频转二级
        if (currentLevel == AlarmLevel.LEVEL_1 && newLevel == AlarmLevel.LEVEL_2) {
            state.level = AlarmLevel.LEVEL_2;
            state.lastAlarmTime = now;
            state.consecutiveCount++;
            state.isMixedType = true; // 标记为混合类型
            incrementCounter(AlarmLevel.LEVEL_2);

            Logger.i(TAG, "报警等级升级: L1→L2, 计数+1 (连续" + state.consecutiveCount + "次)");
            return AlarmAction.UPGRADE_AND_COUNT;
        }

        // 规则3: 二级报警后15秒内触发一级 → 不增加
        if (currentLevel == AlarmLevel.LEVEL_2 && newLevel == AlarmLevel.LEVEL_1) {
            state.lastAlarmTime = now;
            state.consecutiveCount++;
            Logger.i(TAG, "二级报警后触发一级,忽略 (连续" + state.consecutiveCount + "次)");
            return AlarmAction.IGNORE;
        }

        // 规则4: 二级报警后15秒内再次触发二级 → 不增加,延长视频
        if (currentLevel == AlarmLevel.LEVEL_2 && newLevel == AlarmLevel.LEVEL_2) {
            state.lastAlarmTime = now;
            state.consecutiveCount++;
            Logger.i(TAG, "二级报警防抖,忽略 (连续" + state.consecutiveCount + "次)");
            return AlarmAction.EXTEND_VIDEO;
        }

        Logger.w(TAG, "Unexpected alarm combination: " + currentLevel + " → " + newLevel);
        return AlarmAction.IGNORE;
    }

    /**
     * 检查是否应该结束当前录制
     *
     * @param now 当前时间戳
     * @return true=应该结束录制, false=继续录制
     */
    public synchronized boolean shouldStopRecording(long now) {
        if (!state.isRecording) {
            return false;
        }

        long recordingDuration = now - state.firstAlarmTime;
        long timeSinceLastAlarm = now - state.lastAlarmTime;

        // 检查1: 达到最大时长
        long maxDuration = state.isMixedType ? MAX_MIXED_TYPE_DURATION : MAX_SAME_TYPE_DURATION;
        if (recordingDuration >= maxDuration) {
            Logger.i(TAG, "录制时长达到" + (maxDuration / 1000) + "秒,结束录制 (混合类型=" +
                    state.isMixedType + ")");
            resetState();
            return true;
        }

        // 检查2: 15秒后无新报警
        if (timeSinceLastAlarm >= DEBOUNCE_INTERVAL_MS) {
            Logger.i(TAG, "15秒后无新报警,结束录制 (录制时长=" +
                    (recordingDuration / 1000) + "秒)");
            resetState();
            return true;
        }

        return false;
    }

    /**
     * 手动结束录制 (用于外部触发)
     */
    public synchronized void stopRecording() {
        if (state.isRecording) {
            Logger.i(TAG, "手动结束录制");
            resetState();
        }
    }

    /**
     * 重置状态
     */
    private void resetState() {
        state.level = AlarmLevel.NONE;
        state.firstAlarmTime = 0;
        state.lastAlarmTime = 0;
        state.consecutiveCount = 0;
        state.isRecording = false;
        state.isMixedType = false;
    }

    /**
     * 增加计数器
     */
    private void incrementCounter(AlarmLevel level) {
        if (level == AlarmLevel.LEVEL_1) {
            totalLevel1Count++;
        } else if (level == AlarmLevel.LEVEL_2) {
            totalLevel2Count++;
        }
        saveStatistics();
    }

    /**
     * 获取统计数据
     *
     * @return 报警统计
     */
    public synchronized AlarmStatistics getStatistics() {
        return new AlarmStatistics(
                totalLevel1Count,
                totalLevel2Count,
                sessionStartTime,
                state.isRecording,
                state.level
        );
    }

    /**
     * 重置统计 (新一轮哨兵周期)
     */
    public synchronized void resetStatistics() {
        Logger.i(TAG, "重置统计: L1=" + totalLevel1Count + "→0, L2=" +
                totalLevel2Count + "→0");

        totalLevel1Count = 0;
        totalLevel2Count = 0;
        sessionStartTime = System.currentTimeMillis();
        resetState();
        saveStatistics();
    }

    /**
     * 获取当前报警状态
     *
     * @return 当前报警等级
     */
    public synchronized AlarmLevel getCurrentAlarmLevel() {
        return state.level;
    }

    /**
     * 是否正在录制
     *
     * @return true=正在录制
     */
    public synchronized boolean isRecording() {
        return state.isRecording;
    }

    /**
     * 获取当前录制时长 (毫秒)
     *
     * @return 录制时长,未录制返回0
     */
    public synchronized long getRecordingDuration() {
        if (!state.isRecording) {
            return 0;
        }
        return System.currentTimeMillis() - state.firstAlarmTime;
    }

    // ========== 持久化 ==========

    /**
     * 加载统计数据
     */
    private void loadStatistics() {
        totalLevel1Count = preferences.getInt(KEY_TOTAL_LEVEL_1, 0);
        totalLevel2Count = preferences.getInt(KEY_TOTAL_LEVEL_2, 0);
        sessionStartTime = preferences.getLong(KEY_SESSION_START, System.currentTimeMillis());
        Logger.d(TAG, "Loaded statistics: L1=" + totalLevel1Count +
                ", L2=" + totalLevel2Count);
    }

    /**
     * 保存统计数据
     */
    private void saveStatistics() {
        preferences.edit()
                .putInt(KEY_TOTAL_LEVEL_1, totalLevel1Count)
                .putInt(KEY_TOTAL_LEVEL_2, totalLevel2Count)
                .putLong(KEY_SESSION_START, sessionStartTime)
                .apply();
    }
}
