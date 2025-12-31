package com.autoai.sentrymode.core.schedule;

import android.content.Context;
import android.content.SharedPreferences;

import com.autoai.sentrymode.utils.Logger;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 预约持久化存储
 * <p>
 * 使用SharedPreferences存储预约配置:
 * - 保存/加载预约列表
 * - JSON序列化/反序列化
 * - 线程安全
 *
 * @author ICC Team
 * @version 1.0
 */
public class ScheduleStorage {
    private static final String TAG = "ScheduleStorage";

    private static final String PREF_NAME = "sentry_schedules";
    private static final String KEY_SCHEDULES = "schedules";

    private final SharedPreferences prefs;

    public ScheduleStorage(Context context) {
        this.prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /**
     * 保存所有预约配置
     */
    public synchronized boolean saveSchedules(List<ScheduleConfig> schedules) {
        try {
            JSONArray jsonArray = new JSONArray();

            for (ScheduleConfig config : schedules) {
                JSONObject jsonObject = toJson(config);
                jsonArray.put(jsonObject);
            }

            prefs.edit()
                    .putString(KEY_SCHEDULES, jsonArray.toString())
                    .apply();

            Logger.i(TAG, "Saved " + schedules.size() + " schedules");
            return true;

        } catch (JSONException e) {
            Logger.e(TAG, "Failed to save schedules", e);
            return false;
        }
    }

    /**
     * 加载所有预约配置
     */
    public synchronized List<ScheduleConfig> loadSchedules() {
        List<ScheduleConfig> schedules = new ArrayList<>();

        try {
            String jsonStr = prefs.getString(KEY_SCHEDULES, "[]");
            JSONArray jsonArray = new JSONArray(jsonStr);

            for (int i = 0; i < jsonArray.length(); i++) {
                JSONObject jsonObject = jsonArray.getJSONObject(i);
                ScheduleConfig config = fromJson(jsonObject);
                if (config != null) {
                    schedules.add(config);
                }
            }

            Logger.i(TAG, "Loaded " + schedules.size() + " schedules");

        } catch (JSONException e) {
            Logger.e(TAG, "Failed to load schedules", e);
        }

        return schedules;
    }

    /**
     * 添加单个预约
     */
    public synchronized boolean addSchedule(ScheduleConfig config) {
        List<ScheduleConfig> schedules = loadSchedules();

        // 检查是否已存在
        for (ScheduleConfig existing : schedules) {
            if (existing.getId().equals(config.getId())) {
                Logger.w(TAG, "Schedule already exists: " + config.getId());
                return false;
            }
        }

        schedules.add(config);
        return saveSchedules(schedules);
    }

    /**
     * 更新单个预约
     */
    public synchronized boolean updateSchedule(ScheduleConfig config) {
        List<ScheduleConfig> schedules = loadSchedules();

        // 查找并替换
        boolean found = false;
        for (int i = 0; i < schedules.size(); i++) {
            if (schedules.get(i).getId().equals(config.getId())) {
                schedules.set(i, config);
                found = true;
                break;
            }
        }

        if (!found) {
            Logger.w(TAG, "Schedule not found for update: " + config.getId());
            return false;
        }

        return saveSchedules(schedules);
    }

    /**
     * 删除单个预约
     */
    public synchronized boolean deleteSchedule(String scheduleId) {
        List<ScheduleConfig> schedules = loadSchedules();

        // 查找并删除
        boolean removed = schedules.removeIf(config -> config.getId().equals(scheduleId));

        if (!removed) {
            Logger.w(TAG, "Schedule not found for deletion: " + scheduleId);
            return false;
        }

        return saveSchedules(schedules);
    }

    /**
     * 获取单个预约
     */
    public synchronized ScheduleConfig getSchedule(String scheduleId) {
        List<ScheduleConfig> schedules = loadSchedules();

        for (ScheduleConfig config : schedules) {
            if (config.getId().equals(scheduleId)) {
                return config;
            }
        }

        return null;
    }

    /**
     * 清空所有预约
     */
    public synchronized void clearAll() {
        prefs.edit().clear().apply();
        Logger.i(TAG, "Cleared all schedules");
    }

    // ========== JSON序列化/反序列化 ==========

    /**
     * ScheduleConfig → JSON
     */
    private JSONObject toJson(ScheduleConfig config) throws JSONException {
        JSONObject json = new JSONObject();

        json.put("id", config.getId());
        json.put("startTime", config.getStartTime());
        json.put("endTime", config.getEndTime());
        json.put("repeatMode", config.getRepeatMode().getValue());
        json.put("enabled", config.isEnabled());
        json.put("description", config.getDescription());

        // 周重复配置
        if (config.getWeekDays() != null) {
            JSONArray weekDaysArray = new JSONArray();
            for (boolean day : config.getWeekDays()) {
                weekDaysArray.put(day);
            }
            json.put("weekDays", weekDaysArray);
        }

        return json;
    }

    /**
     * JSON → ScheduleConfig
     */
    private ScheduleConfig fromJson(JSONObject json) {
        try {
            ScheduleConfig.Builder builder = new ScheduleConfig.Builder()
                    .id(json.getString("id"))
                    .startTime(json.getLong("startTime"))
                    .endTime(json.optLong("endTime", 0))
                    .repeatMode(ScheduleConfig.RepeatMode.fromValue(json.getInt("repeatMode")))
                    .enabled(json.getBoolean("enabled"))
                    .description(json.optString("description", ""));

            // 周重复配置
            if (json.has("weekDays")) {
                JSONArray weekDaysArray = json.getJSONArray("weekDays");
                boolean[] weekDays = new boolean[7];
                for (int i = 0; i < 7 && i < weekDaysArray.length(); i++) {
                    weekDays[i] = weekDaysArray.getBoolean(i);
                }
                builder.weekDays(weekDays);
            }

            return builder.build();

        } catch (JSONException e) {
            Logger.e(TAG, "Failed to parse schedule from JSON", e);
            return null;
        }
    }
}
