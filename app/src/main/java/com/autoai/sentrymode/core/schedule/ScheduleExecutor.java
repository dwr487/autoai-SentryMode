package com.autoai.sentrymode.core.schedule;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.autoai.sentrymode.core.service.SentryService;
import com.autoai.sentrymode.utils.Logger;

/**
 * 预约执行器
 * <p>
 * 基于AlarmManager实现预约触发:
 * - 设置系统闹钟
 * - 接收闹钟广播
 * - 触发哨兵模式
 *
 * @author ICC Team
 * @version 1.0
 */
public class ScheduleExecutor {
    private static final String TAG = "ScheduleExecutor";

    // 广播Action
    public static final String ACTION_SCHEDULE_TRIGGER = "com.autoai.sentrymode.ACTION_SCHEDULE_TRIGGER";
    public static final String EXTRA_SCHEDULE_ID = "schedule_id";

    private final Context context;
    private final AlarmManager alarmManager;

    public ScheduleExecutor(Context context) {
        this.context = context.getApplicationContext();
        this.alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
    }

    /**
     * 设置预约闹钟
     *
     * @param config 预约配置
     * @return 是否设置成功
     */
    public boolean scheduleAlarm(ScheduleConfig config) {
        if (!config.isEnabled()) {
            Logger.w(TAG, "Schedule is disabled: " + config.getId());
            return false;
        }

        // 计算下一次触发时间
        long nextTriggerTime = config.getNextTriggerTime(System.currentTimeMillis());
        if (nextTriggerTime == 0) {
            Logger.w(TAG, "No next trigger time for schedule: " + config.getId());
            return false;
        }

        // 创建PendingIntent
        PendingIntent pendingIntent = createPendingIntent(config.getId());

        try {
            // 设置闹钟 (精确触发)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                // Android 6.0+ 使用 setExactAndAllowWhileIdle (可在Doze模式下触发)
                alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextTriggerTime,
                        pendingIntent
                );
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
                // Android 4.4+ 使用 setExact
                alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        nextTriggerTime,
                        pendingIntent
                );
            } else {
                // Android 4.4以下 使用 set
                alarmManager.set(
                        AlarmManager.RTC_WAKEUP,
                        nextTriggerTime,
                        pendingIntent
                );
            }

            Logger.i(TAG, String.format("Scheduled alarm for %s at %d (%s)",
                    config.getId(), nextTriggerTime,
                    new java.util.Date(nextTriggerTime)));
            return true;

        } catch (SecurityException e) {
            Logger.e(TAG, "Failed to schedule alarm (permission denied)", e);
            return false;
        }
    }

    /**
     * 取消预约闹钟
     *
     * @param scheduleId 预约ID
     */
    public void cancelAlarm(String scheduleId) {
        PendingIntent pendingIntent = createPendingIntent(scheduleId);
        alarmManager.cancel(pendingIntent);
        pendingIntent.cancel();

        Logger.i(TAG, "Cancelled alarm for schedule: " + scheduleId);
    }

    /**
     * 创建PendingIntent
     */
    private PendingIntent createPendingIntent(String scheduleId) {
        Intent intent = new Intent(context, ScheduleAlarmReceiver.class);
        intent.setAction(ACTION_SCHEDULE_TRIGGER);
        intent.putExtra(EXTRA_SCHEDULE_ID, scheduleId);

        int requestCode = scheduleId.hashCode();
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                flags
        );
    }

    /**
     * 闹钟广播接收器
     */
    public static class ScheduleAlarmReceiver extends BroadcastReceiver {
        private static final String TAG = "ScheduleAlarmReceiver";

        @Override
        public void onReceive(Context context, Intent intent) {
            if (!ACTION_SCHEDULE_TRIGGER.equals(intent.getAction())) {
                return;
            }

            String scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID);
            if (scheduleId == null) {
                Logger.e(TAG, "Missing schedule ID in broadcast");
                return;
            }

            Logger.i(TAG, "Received schedule trigger: " + scheduleId);

            // 加载预约配置
            ScheduleStorage storage = new ScheduleStorage(context);
            ScheduleConfig config = storage.getSchedule(scheduleId);

            if (config == null) {
                Logger.e(TAG, "Schedule not found: " + scheduleId);
                return;
            }

            if (!config.isEnabled()) {
                Logger.w(TAG, "Schedule is disabled: " + scheduleId);
                return;
            }

            // 触发哨兵模式
            Logger.i(TAG, "Triggering Sentry Mode from schedule: " + config.getDescription());
            startSentryMode(context, config);

            // 如果是周期性预约, 重新设置下一次闹钟
            if (config.getRepeatMode() != ScheduleConfig.RepeatMode.ONCE) {
                ScheduleExecutor executor = new ScheduleExecutor(context);
                executor.scheduleAlarm(config);
            }
        }

        /**
         * 启动哨兵模式
         */
        private void startSentryMode(Context context, ScheduleConfig config) {
            Intent serviceIntent = new Intent(context, SentryService.class);
            serviceIntent.putExtra(SentryService.EXTRA_COMMAND, SentryService.CMD_START);
            serviceIntent.putExtra(SentryService.EXTRA_SOURCE, SentryService.SOURCE_REMOTE);
            serviceIntent.putExtra("schedule_id", config.getId());

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }

            Logger.i(TAG, "Started SentryService from schedule: " + config.getId());
        }
    }
}
