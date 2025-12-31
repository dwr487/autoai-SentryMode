package com.autoai.sentrymode.core.schedule;

import androidx.annotation.NonNull;

import java.util.Calendar;
import java.util.Objects;

/**
 * 预约配置类
 * <p>
 * 定义哨兵模式的预约触发规则:
 * - 单次预约
 * - 周期性预约 (每天/每周/工作日/周末)
 * - 时间范围 (开始时间-结束时间)
 *
 * @author ICC Team
 * @version 1.0
 */
public class ScheduleConfig {

    /**
     * 重复模式
     */
    public enum RepeatMode {
        ONCE("单次", 0),
        DAILY("每天", 1),
        WEEKLY("每周", 2),
        WORKDAY("工作日", 3),
        WEEKEND("周末", 4);

        private final String displayName;
        private final int value;

        RepeatMode(String displayName, int value) {
            this.displayName = displayName;
            this.value = value;
        }

        public String getDisplayName() {
            return displayName;
        }

        public int getValue() {
            return value;
        }

        public static RepeatMode fromValue(int value) {
            for (RepeatMode mode : values()) {
                if (mode.value == value) {
                    return mode;
                }
            }
            return ONCE;
        }
    }

    private final String id;                // 预约ID (唯一标识)
    private final long startTime;           // 开始时间 (Unix时间戳 ms)
    private final long endTime;             // 结束时间 (Unix时间戳 ms, 0表示无结束时间)
    private final RepeatMode repeatMode;    // 重复模式
    private final boolean enabled;          // 是否启用
    private final String description;       // 描述信息

    // 周重复配置 (仅当 repeatMode = WEEKLY 时有效)
    private final boolean[] weekDays;       // 周一到周日 [0]=周一, [6]=周日

    private ScheduleConfig(Builder builder) {
        this.id = builder.id;
        this.startTime = builder.startTime;
        this.endTime = builder.endTime;
        this.repeatMode = builder.repeatMode;
        this.enabled = builder.enabled;
        this.description = builder.description;
        this.weekDays = builder.weekDays;
    }

    // Getters
    public String getId() {
        return id;
    }

    public long getStartTime() {
        return startTime;
    }

    public long getEndTime() {
        return endTime;
    }

    public RepeatMode getRepeatMode() {
        return repeatMode;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getDescription() {
        return description;
    }

    public boolean[] getWeekDays() {
        return weekDays;
    }

    /**
     * 检查指定时间是否在预约范围内
     */
    public boolean isInRange(long timestamp) {
        if (!enabled) {
            return false;
        }

        // 检查是否在时间范围内
        if (timestamp < startTime) {
            return false;
        }

        if (endTime > 0 && timestamp > endTime) {
            return false;
        }

        return true;
    }

    /**
     * 检查指定时间是否应该触发预约
     */
    public boolean shouldTrigger(long timestamp) {
        if (!isInRange(timestamp)) {
            return false;
        }

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timestamp);

        switch (repeatMode) {
            case ONCE:
                // 单次预约: 只在开始时间触发
                return Math.abs(timestamp - startTime) < 60000; // 1分钟误差

            case DAILY:
                // 每天: 检查时分是否匹配
                return matchesTimeOfDay(timestamp, startTime);

            case WEEKLY:
                // 每周: 检查星期和时分是否匹配
                int dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                int index = (dayOfWeek + 5) % 7; // 转换: 周日=0 → 周一=0
                return weekDays[index] && matchesTimeOfDay(timestamp, startTime);

            case WORKDAY:
                // 工作日 (周一到周五)
                dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                boolean isWorkday = dayOfWeek >= Calendar.MONDAY && dayOfWeek <= Calendar.FRIDAY;
                return isWorkday && matchesTimeOfDay(timestamp, startTime);

            case WEEKEND:
                // 周末 (周六周日)
                dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
                boolean isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY;
                return isWeekend && matchesTimeOfDay(timestamp, startTime);

            default:
                return false;
        }
    }

    /**
     * 检查两个时间戳的时分是否匹配 (忽略日期)
     */
    private boolean matchesTimeOfDay(long timestamp1, long timestamp2) {
        Calendar cal1 = Calendar.getInstance();
        cal1.setTimeInMillis(timestamp1);

        Calendar cal2 = Calendar.getInstance();
        cal2.setTimeInMillis(timestamp2);

        int hour1 = cal1.get(Calendar.HOUR_OF_DAY);
        int minute1 = cal1.get(Calendar.MINUTE);

        int hour2 = cal2.get(Calendar.HOUR_OF_DAY);
        int minute2 = cal2.get(Calendar.MINUTE);

        return hour1 == hour2 && minute1 == minute2;
    }

    /**
     * 计算下一次触发时间
     *
     * @param currentTime 当前时间
     * @return 下一次触发时间 (Unix时间戳 ms), 0表示无下次触发
     */
    public long getNextTriggerTime(long currentTime) {
        if (!enabled) {
            return 0;
        }

        // 单次预约
        if (repeatMode == RepeatMode.ONCE) {
            return (startTime > currentTime) ? startTime : 0;
        }

        // 周期性预约: 从当前时间开始查找
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(currentTime);

        // 先设置为今天的预约时间
        Calendar scheduleCal = Calendar.getInstance();
        scheduleCal.setTimeInMillis(startTime);
        int targetHour = scheduleCal.get(Calendar.HOUR_OF_DAY);
        int targetMinute = scheduleCal.get(Calendar.MINUTE);

        cal.set(Calendar.HOUR_OF_DAY, targetHour);
        cal.set(Calendar.MINUTE, targetMinute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);

        // 如果今天的时间已过, 从明天开始
        if (cal.getTimeInMillis() <= currentTime) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        // 查找接下来30天内的触发时间
        for (int i = 0; i < 30; i++) {
            long candidateTime = cal.getTimeInMillis();

            // 检查是否超出结束时间
            if (endTime > 0 && candidateTime > endTime) {
                return 0;
            }

            // 检查是否满足重复条件
            if (shouldTrigger(candidateTime)) {
                return candidateTime;
            }

            // 下一天
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }

        return 0; // 30天内无触发
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ScheduleConfig that = (ScheduleConfig) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @NonNull
    @Override
    public String toString() {
        return "ScheduleConfig{" +
                "id='" + id + '\'' +
                ", startTime=" + startTime +
                ", endTime=" + endTime +
                ", repeatMode=" + repeatMode +
                ", enabled=" + enabled +
                ", description='" + description + '\'' +
                '}';
    }

    /**
     * Builder模式
     */
    public static class Builder {
        private String id;
        private long startTime;
        private long endTime = 0;
        private RepeatMode repeatMode = RepeatMode.ONCE;
        private boolean enabled = true;
        private String description = "";
        private boolean[] weekDays = new boolean[7]; // 默认全false

        public Builder() {
            // 生成默认ID
            this.id = "schedule_" + System.currentTimeMillis();
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder startTime(long startTime) {
            this.startTime = startTime;
            return this;
        }

        public Builder endTime(long endTime) {
            this.endTime = endTime;
            return this;
        }

        public Builder repeatMode(RepeatMode repeatMode) {
            this.repeatMode = repeatMode;
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        /**
         * 设置周重复配置
         *
         * @param weekDays 长度为7的数组, [0]=周一, [6]=周日
         */
        public Builder weekDays(boolean[] weekDays) {
            if (weekDays.length != 7) {
                throw new IllegalArgumentException("weekDays array must have length 7");
            }
            this.weekDays = weekDays;
            return this;
        }

        /**
         * 设置周重复配置 (可变参数版本)
         *
         * @param days Calendar.MONDAY, Calendar.TUESDAY, ...
         */
        public Builder weekDays(int... days) {
            this.weekDays = new boolean[7];
            for (int day : days) {
                int index = (day + 5) % 7; // 转换: Calendar.SUNDAY=1 → index=6
                this.weekDays[index] = true;
            }
            return this;
        }

        public ScheduleConfig build() {
            if (startTime <= 0) {
                throw new IllegalArgumentException("startTime must be > 0");
            }
            if (endTime > 0 && endTime < startTime) {
                throw new IllegalArgumentException("endTime must be >= startTime");
            }
            return new ScheduleConfig(this);
        }
    }
}
