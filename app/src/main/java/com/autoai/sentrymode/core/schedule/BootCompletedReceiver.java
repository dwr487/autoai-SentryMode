package com.autoai.sentrymode.core.schedule;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.autoai.sentrymode.utils.Logger;

/**
 * 系统启动监听器
 * <p>
 * 监听系统重启事件, 恢复所有预约:
 * - BOOT_COMPLETED: 系统启动完成
 * - QUICKBOOT_POWERON: 快速启动 (部分设备)
 *
 * @author ICC Team
 * @version 1.0
 */
public class BootCompletedReceiver extends BroadcastReceiver {
    private static final String TAG = "BootCompletedReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();

        if (Intent.ACTION_BOOT_COMPLETED.equals(action) ||
                "android.intent.action.QUICKBOOT_POWERON".equals(action)) {

            Logger.i(TAG, "System boot completed, restoring schedules");

            // 恢复所有预约到AlarmManager
            ScheduleManager manager = ScheduleManager.getInstance(context);
            manager.syncAllSchedules();

            Logger.i(TAG, "Schedules restored successfully");
        }
    }
}
