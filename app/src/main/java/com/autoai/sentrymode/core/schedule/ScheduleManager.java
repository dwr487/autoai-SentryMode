package com.autoai.sentrymode.core.schedule;

import android.content.Context;

import com.autoai.sentrymode.utils.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 预约管理器
 * <p>
 * 统一管理哨兵模式的预约功能:
 * - 添加/删除/更新预约
 * - 启用/禁用预约
 * - 预约冲突检测
 * - 同步所有预约到AlarmManager
 *
 * @author ICC Team
 * @version 1.0
 */
public class ScheduleManager {
    private static final String TAG = "ScheduleManager";

    private static volatile ScheduleManager instance;

    private final Context context;
    private final ScheduleStorage storage;
    private final ScheduleExecutor executor;

    // 预约监听器
    public interface ScheduleListener {
        void onScheduleAdded(ScheduleConfig config);

        void onScheduleUpdated(ScheduleConfig config);

        void onScheduleDeleted(String scheduleId);

        void onScheduleTriggered(String scheduleId);
    }

    private final List<ScheduleListener> listeners = new ArrayList<>();

    private ScheduleManager(Context context) {
        this.context = context.getApplicationContext();
        this.storage = new ScheduleStorage(context);
        this.executor = new ScheduleExecutor(context);
    }

    /**
     * 获取单例
     */
    public static ScheduleManager getInstance(Context context) {
        if (instance == null) {
            synchronized (ScheduleManager.class) {
                if (instance == null) {
                    instance = new ScheduleManager(context);
                }
            }
        }
        return instance;
    }

    /**
     * 添加预约
     */
    public boolean addSchedule(ScheduleConfig config) {
        Logger.i(TAG, "Adding schedule: " + config);

        // 检查冲突
        if (hasConflict(config)) {
            Logger.w(TAG, "Schedule conflicts with existing schedule");
            return false;
        }

        // 保存到存储
        if (!storage.addSchedule(config)) {
            Logger.e(TAG, "Failed to save schedule");
            return false;
        }

        // 设置闹钟
        if (config.isEnabled()) {
            executor.scheduleAlarm(config);
        }

        // 通知监听器
        notifyScheduleAdded(config);

        Logger.i(TAG, "Schedule added successfully: " + config.getId());
        return true;
    }

    /**
     * 更新预约
     */
    public boolean updateSchedule(ScheduleConfig config) {
        Logger.i(TAG, "Updating schedule: " + config);

        // 检查是否存在
        ScheduleConfig existing = storage.getSchedule(config.getId());
        if (existing == null) {
            Logger.w(TAG, "Schedule not found for update: " + config.getId());
            return false;
        }

        // 检查冲突 (排除自己)
        if (hasConflict(config, config.getId())) {
            Logger.w(TAG, "Updated schedule conflicts with existing schedule");
            return false;
        }

        // 保存到存储
        if (!storage.updateSchedule(config)) {
            Logger.e(TAG, "Failed to update schedule");
            return false;
        }

        // 取消旧闹钟
        executor.cancelAlarm(config.getId());

        // 设置新闹钟
        if (config.isEnabled()) {
            executor.scheduleAlarm(config);
        }

        // 通知监听器
        notifyScheduleUpdated(config);

        Logger.i(TAG, "Schedule updated successfully: " + config.getId());
        return true;
    }

    /**
     * 删除预约
     */
    public boolean deleteSchedule(String scheduleId) {
        Logger.i(TAG, "Deleting schedule: " + scheduleId);

        // 取消闹钟
        executor.cancelAlarm(scheduleId);

        // 从存储删除
        if (!storage.deleteSchedule(scheduleId)) {
            Logger.e(TAG, "Failed to delete schedule");
            return false;
        }

        // 通知监听器
        notifyScheduleDeleted(scheduleId);

        Logger.i(TAG, "Schedule deleted successfully: " + scheduleId);
        return true;
    }

    /**
     * 启用预约
     */
    public boolean enableSchedule(String scheduleId) {
        ScheduleConfig config = storage.getSchedule(scheduleId);
        if (config == null) {
            Logger.w(TAG, "Schedule not found: " + scheduleId);
            return false;
        }

        if (config.isEnabled()) {
            Logger.i(TAG, "Schedule already enabled: " + scheduleId);
            return true;
        }

        // 创建启用的配置
        ScheduleConfig updatedConfig = new ScheduleConfig.Builder()
                .id(config.getId())
                .startTime(config.getStartTime())
                .endTime(config.getEndTime())
                .repeatMode(config.getRepeatMode())
                .enabled(true)
                .description(config.getDescription())
                .weekDays(config.getWeekDays())
                .build();

        return updateSchedule(updatedConfig);
    }

    /**
     * 禁用预约
     */
    public boolean disableSchedule(String scheduleId) {
        ScheduleConfig config = storage.getSchedule(scheduleId);
        if (config == null) {
            Logger.w(TAG, "Schedule not found: " + scheduleId);
            return false;
        }

        if (!config.isEnabled()) {
            Logger.i(TAG, "Schedule already disabled: " + scheduleId);
            return true;
        }

        // 创建禁用的配置
        ScheduleConfig updatedConfig = new ScheduleConfig.Builder()
                .id(config.getId())
                .startTime(config.getStartTime())
                .endTime(config.getEndTime())
                .repeatMode(config.getRepeatMode())
                .enabled(false)
                .description(config.getDescription())
                .weekDays(config.getWeekDays())
                .build();

        return updateSchedule(updatedConfig);
    }

    /**
     * 获取所有预约
     */
    public List<ScheduleConfig> getAllSchedules() {
        return storage.loadSchedules();
    }

    /**
     * 获取单个预约
     */
    public ScheduleConfig getSchedule(String scheduleId) {
        return storage.getSchedule(scheduleId);
    }

    /**
     * 同步所有预约到AlarmManager
     * (系统重启后需要调用此方法重新设置闹钟)
     */
    public void syncAllSchedules() {
        Logger.i(TAG, "Syncing all schedules to AlarmManager");

        List<ScheduleConfig> schedules = storage.loadSchedules();
        int syncedCount = 0;

        for (ScheduleConfig config : schedules) {
            if (config.isEnabled()) {
                if (executor.scheduleAlarm(config)) {
                    syncedCount++;
                }
            }
        }

        Logger.i(TAG, "Synced " + syncedCount + " schedules");
    }

    /**
     * 清空所有预约
     */
    public void clearAllSchedules() {
        Logger.i(TAG, "Clearing all schedules");

        // 取消所有闹钟
        List<ScheduleConfig> schedules = storage.loadSchedules();
        for (ScheduleConfig config : schedules) {
            executor.cancelAlarm(config.getId());
        }

        // 清空存储
        storage.clearAll();

        Logger.i(TAG, "All schedules cleared");
    }

    /**
     * 检查预约冲突
     *
     * @param config 待检查的预约
     * @return 是否有冲突
     */
    public boolean hasConflict(ScheduleConfig config) {
        return hasConflict(config, null);
    }

    /**
     * 检查预约冲突 (排除指定ID)
     *
     * @param config    待检查的预约
     * @param excludeId 排除的预约ID
     * @return 是否有冲突
     */
    private boolean hasConflict(ScheduleConfig config, String excludeId) {
        List<ScheduleConfig> schedules = storage.loadSchedules();

        for (ScheduleConfig existing : schedules) {
            // 跳过自己
            if (excludeId != null && existing.getId().equals(excludeId)) {
                continue;
            }

            // 跳过禁用的预约
            if (!existing.isEnabled()) {
                continue;
            }

            // 检查时间范围是否重叠
            if (isTimeRangeOverlap(config, existing)) {
                Logger.d(TAG, "Conflict detected with schedule: " + existing.getId());
                return true;
            }
        }

        return false;
    }

    /**
     * 检查两个预约的时间范围是否重叠
     */
    private boolean isTimeRangeOverlap(ScheduleConfig a, ScheduleConfig b) {
        // 获取两个预约的下一次触发时间
        long currentTime = System.currentTimeMillis();
        long aNextTime = a.getNextTriggerTime(currentTime);
        long bNextTime = b.getNextTriggerTime(currentTime);

        // 如果任一预约无下次触发时间, 则无冲突
        if (aNextTime == 0 || bNextTime == 0) {
            return false;
        }

        // 简化版本: 如果下次触发时间相同 (误差10分钟内), 则认为冲突
        long timeDiff = Math.abs(aNextTime - bNextTime);
        return timeDiff < 10 * 60 * 1000; // 10分钟
    }

    // ========== 监听器管理 ==========

    public void addListener(ScheduleListener listener) {
        synchronized (listeners) {
            if (!listeners.contains(listener)) {
                listeners.add(listener);
            }
        }
    }

    public void removeListener(ScheduleListener listener) {
        synchronized (listeners) {
            listeners.remove(listener);
        }
    }

    private void notifyScheduleAdded(ScheduleConfig config) {
        synchronized (listeners) {
            for (ScheduleListener listener : listeners) {
                listener.onScheduleAdded(config);
            }
        }
    }

    private void notifyScheduleUpdated(ScheduleConfig config) {
        synchronized (listeners) {
            for (ScheduleListener listener : listeners) {
                listener.onScheduleUpdated(config);
            }
        }
    }

    private void notifyScheduleDeleted(String scheduleId) {
        synchronized (listeners) {
            for (ScheduleListener listener : listeners) {
                listener.onScheduleDeleted(scheduleId);
            }
        }
    }

    public void notifyScheduleTriggered(String scheduleId) {
        synchronized (listeners) {
            for (ScheduleListener listener : listeners) {
                listener.onScheduleTriggered(scheduleId);
            }
        }
    }
}
