package com.autoai.sentrymode.ui.activity;

import android.app.TimePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

import com.autoai.sentrymode.R;
import com.autoai.sentrymode.core.schedule.ScheduleConfig;
import com.autoai.sentrymode.core.schedule.ScheduleManager;
import com.autoai.sentrymode.utils.Logger;

import java.util.Calendar;

/**
 * 哨兵模式预约设置界面
 */
public class SettingsActivity extends AppCompatActivity {
    private static final String TAG = "SettingsActivity";
    private static final String PREFS_NAME = "SentrySettings";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_START_HOUR = "start_hour";
    private static final String KEY_START_MINUTE = "start_minute";
    private static final String KEY_END_HOUR = "end_hour";
    private static final String KEY_END_MINUTE = "end_minute";
    private static final String KEY_REPEAT_MODE = "repeat_mode"; // 0: 单次, 1: 每天

    private SwitchCompat switchEnable;
    private RelativeLayout layoutStartTime;
    private RelativeLayout layoutEndTime;
    private TextView textStartTime;
    private TextView textEndTime;
    private RadioGroup radioGroupRepeat;
    private Button btnSave;

    private int startHour = 22;   // 默认下午10:30
    private int startMinute = 30;
    private int endHour = 10;     // 默认次日上午10:30
    private int endMinute = 30;
    private int repeatMode = 1;   // 默认每天

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        Logger.i(TAG, "SettingsActivity created");

        initViews();
        loadSettings();
        setupListeners();
    }

    private void initViews() {
        switchEnable = findViewById(R.id.switch_enable);
        layoutStartTime = findViewById(R.id.layout_start_time);
        layoutEndTime = findViewById(R.id.layout_end_time);
        textStartTime = findViewById(R.id.text_start_time);
        textEndTime = findViewById(R.id.text_end_time);
        radioGroupRepeat = findViewById(R.id.radio_group_repeat);
        btnSave = findViewById(R.id.btn_save);
    }

    /**
     * 从SharedPreferences加载设置
     */
    private void loadSettings() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        boolean enabled = prefs.getBoolean(KEY_ENABLED, false);
        startHour = prefs.getInt(KEY_START_HOUR, 22);
        startMinute = prefs.getInt(KEY_START_MINUTE, 30);
        endHour = prefs.getInt(KEY_END_HOUR, 10);
        endMinute = prefs.getInt(KEY_END_MINUTE, 30);
        repeatMode = prefs.getInt(KEY_REPEAT_MODE, 1);

        switchEnable.setChecked(enabled);
        updateTimeDisplay();

        if (repeatMode == 0) {
            radioGroupRepeat.check(R.id.radio_once);
        } else {
            radioGroupRepeat.check(R.id.radio_daily);
        }

        Logger.i(TAG, "Settings loaded - enabled: " + enabled + ", start: " + startHour + ":" + startMinute + ", end: " + endHour + ":" + endMinute + ", repeat: " + repeatMode);
    }

    private void setupListeners() {
        // 开关监听
        switchEnable.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Logger.i(TAG, "Schedule enabled: " + isChecked);
            if (isChecked) {
                Toast.makeText(this, "哨兵模式预约已启用", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "哨兵模式预约已关闭", Toast.LENGTH_SHORT).show();
            }
        });

        // 开始时间点击
        layoutStartTime.setOnClickListener(v -> showTimePicker(true));

        // 结束时间点击
        layoutEndTime.setOnClickListener(v -> showTimePicker(false));

        // 循环模式切换
        radioGroupRepeat.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.radio_once) {
                repeatMode = 0;
                Logger.i(TAG, "Repeat mode: 单次");
            } else if (checkedId == R.id.radio_daily) {
                repeatMode = 1;
                Logger.i(TAG, "Repeat mode: 每天");
            }
        });

        // 保存按钮
        btnSave.setOnClickListener(v -> saveSettings());
    }

    /**
     * 显示时间选择器
     * @param isStartTime true表示开始时间，false表示结束时间
     */
    private void showTimePicker(final boolean isStartTime) {
        int hour = isStartTime ? startHour : endHour;
        int minute = isStartTime ? startMinute : endMinute;

        TimePickerDialog timePickerDialog = new TimePickerDialog(
                this,
                (view, selectedHour, selectedMinute) -> {
                    if (isStartTime) {
                        startHour = selectedHour;
                        startMinute = selectedMinute;
                        Logger.i(TAG, "Start time selected: " + selectedHour + ":" + selectedMinute);
                    } else {
                        endHour = selectedHour;
                        endMinute = selectedMinute;
                        Logger.i(TAG, "End time selected: " + selectedHour + ":" + selectedMinute);
                    }
                    updateTimeDisplay();
                },
                hour,
                minute,
                true  // 24小时制
        );

        timePickerDialog.show();
    }

    /**
     * 更新时间显示
     */
    private void updateTimeDisplay() {
        String startTimeStr = formatTime(startHour, startMinute, false);
        String endTimeStr = formatTime(endHour, endMinute, true);

        textStartTime.setText(startTimeStr);
        textEndTime.setText(endTimeStr);
    }

    /**
     * 格式化时间显示
     * @param hour 小时
     * @param minute 分钟
     * @param showNextDay 是否显示"次日"
     * @return 格式化的时间字符串
     */
    private String formatTime(int hour, int minute, boolean showNextDay) {
        String period = hour < 12 ? "上午" : "下午";
        int displayHour = hour;
        if (hour > 12) {
            displayHour = hour - 12;
        } else if (hour == 0) {
            displayHour = 12;
        }

        String prefix = showNextDay ? "次日 " : "";
        return String.format("%s%s %d:%02d", prefix, period, displayHour, minute);
    }

    /**
     * 保存设置到SharedPreferences
     */
    private void saveSettings() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();

        editor.putBoolean(KEY_ENABLED, switchEnable.isChecked());
        editor.putInt(KEY_START_HOUR, startHour);
        editor.putInt(KEY_START_MINUTE, startMinute);
        editor.putInt(KEY_END_HOUR, endHour);
        editor.putInt(KEY_END_MINUTE, endMinute);
        editor.putInt(KEY_REPEAT_MODE, repeatMode);

        editor.apply();

        Logger.i(TAG, "Settings saved");
        Toast.makeText(this, "设置已保存", Toast.LENGTH_SHORT).show();

        ScheduleManager scheduleManager = ScheduleManager.getInstance(this);

        // 如果启用了预约，则调度定时任务
        if (switchEnable.isChecked()) {
            scheduleTask();
        } else {
            // 如果关闭了预约，则取消定时任务
            boolean deleted = scheduleManager.deleteSchedule("sentry_schedule_default");
            Logger.i(TAG, "Schedule disabled and deleted: " + deleted);
            Toast.makeText(this, "预约已取消", Toast.LENGTH_SHORT).show();
        }

        // 延迟finish，避免与Toast动画冲突导致DeadObjectException
        btnSave.postDelayed(this::finish, 300);
    }

    /**
     * 调度定时任务
     */
    private void scheduleTask() {
        Logger.i(TAG, "Schedule task - Start: " + startHour + ":" + startMinute + ", End: " + endHour + ":" + endMinute + ", Repeat: " + (repeatMode == 1 ? "Daily" : "Once"));

        // 构建开始时间
        Calendar startCalendar = Calendar.getInstance();
        startCalendar.set(Calendar.HOUR_OF_DAY, startHour);
        startCalendar.set(Calendar.MINUTE, startMinute);
        startCalendar.set(Calendar.SECOND, 0);
        startCalendar.set(Calendar.MILLISECOND, 0);

        // 如果开始时间已过，则设置为明天
        if (startCalendar.getTimeInMillis() <= System.currentTimeMillis()) {
            startCalendar.add(Calendar.DAY_OF_MONTH, 1);
        }

        // 构建结束时间
        Calendar endCalendar = Calendar.getInstance();
        endCalendar.set(Calendar.HOUR_OF_DAY, endHour);
        endCalendar.set(Calendar.MINUTE, endMinute);
        endCalendar.set(Calendar.SECOND, 0);
        endCalendar.set(Calendar.MILLISECOND, 0);

        // 如果结束时间早于开始时间，则结束时间为次日
        if (endCalendar.getTimeInMillis() <= startCalendar.getTimeInMillis()) {
            endCalendar.add(Calendar.DAY_OF_MONTH, 1);
        }

        // 创建预约配置
        ScheduleConfig.RepeatMode mode = repeatMode == 1
                ? ScheduleConfig.RepeatMode.DAILY
                : ScheduleConfig.RepeatMode.ONCE;

        ScheduleConfig config = new ScheduleConfig.Builder()
                .id("sentry_schedule_default")
                .startTime(startCalendar.getTimeInMillis())
                .endTime(endCalendar.getTimeInMillis())
                .repeatMode(mode)
                .enabled(true)
                .description("哨兵模式预约")
                .build();

        // 使用ScheduleManager添加或更新预约
        ScheduleManager scheduleManager = ScheduleManager.getInstance(this);

        // 先检查是否已存在，如果存在则更新，否则添加
        ScheduleConfig existingConfig = scheduleManager.getSchedule("sentry_schedule_default");
        boolean success;
        if (existingConfig != null) {
            success = scheduleManager.updateSchedule(config);
            Logger.i(TAG, "Updated existing schedule: " + success);
        } else {
            success = scheduleManager.addSchedule(config);
            Logger.i(TAG, "Added new schedule: " + success);
        }

        if (success) {
            Toast.makeText(this, "预约已设置，将在" + formatTime(startHour, startMinute, false) + "自动启动", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, "预约设置失败，请重试", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Logger.i(TAG, "SettingsActivity destroyed");
    }
}
