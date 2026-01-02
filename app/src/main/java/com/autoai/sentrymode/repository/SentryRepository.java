package com.autoai.sentrymode.repository;

import android.content.Context;
import android.content.Intent;

import com.autoai.sentrymode.core.service.SentryService;
import com.autoai.sentrymode.core.statemachine.SentryState;
import com.autoai.sentrymode.utils.Logger;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 哨兵模式 Repository (Facade 模式)
 * <p>
 * 职责:
 * 1. 作为 ViewModel 唯一业务入口
 * 2. 封装 Service 启动/停止逻辑
 * 3. 业务编排 (状态查询、视频管理、云端同步)
 * 4. 不保存状态,所有状态由 Service 管理
 * <p>
 * 禁止事项:
 * - 不直接操作 HAL/SDK
 * - 不做条件判断 (SOC/OTA/故障)
 * - 不保存哨兵当前状态
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentryRepository {
    private static final String TAG = "SentryRepository";

    private final Context context;
    private static volatile SentryRepository instance;

    // TODO: 添加其他依赖
    // private final CloudAdapter cloudAdapter;

    // 状态监听器
    private StateObserver stateObserver;

    private SentryRepository(Context context) {
        this.context = context.getApplicationContext();
        // this.cloudAdapter = new CloudAdapter(context);
    }

    /**
     * 状态观察者接口
     */
    public interface StateObserver {
        void onStateChanged(SentryState newState);
    }

    public static SentryRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (SentryRepository.class) {
                if (instance == null) {
                    instance = new SentryRepository(context);
                }
            }
        }
        return instance;
    }

    // ========== 哨兵模式控制 ==========

    /**
     * 启动哨兵模式 (本地)
     */
    public void startSentryLocal() {
        Logger.i(TAG, "Start sentry mode (Local)");
        startSentryService(SentryService.SOURCE_LOCAL, SentryService.CMD_START);
    }

    /**
     * 启动哨兵模式 (远程)
     */
    public void startSentryRemote() {
        Logger.i(TAG, "Start sentry mode (Remote)");
        startSentryService(SentryService.SOURCE_REMOTE, SentryService.CMD_START);
    }

    /**
     * 停止哨兵模式 (本地)
     */
    public void stopSentryLocal() {
        Logger.i(TAG, "Stop sentry mode (Local)");
        startSentryService(SentryService.SOURCE_LOCAL, SentryService.CMD_STOP);
    }

    /**
     * 停止哨兵模式 (远程)
     */
    public void stopSentryRemote() {
        Logger.i(TAG, "Stop sentry mode (Remote)");
        startSentryService(SentryService.SOURCE_REMOTE, SentryService.CMD_STOP);
    }

    /**
     * 启动 Service 并发送命令
     */
    private void startSentryService(int source, int command) {
        Intent intent = new Intent(context, SentryService.class);
        intent.putExtra(SentryService.EXTRA_SOURCE, source);
        intent.putExtra(SentryService.EXTRA_COMMAND, command);
        context.startForegroundService(intent);
    }

    // ========== 状态查询 ==========

    /**
     * 查询当前哨兵状态
     * TODO: 通过 AIDL 或 ContentProvider 实现
     */
    public SentryState getCurrentState() {
        // TODO: 通过 AIDL 查询
        Logger.d(TAG, "Get current state (TODO)");
        return SentryState.INACTIVE;
    }

    /**
     * 检查哨兵是否激活
     */
    public boolean isActive() {
        SentryState state = getCurrentState();
        return state == SentryState.ACTIVE || state == SentryState.PRE_ARMED;
    }

    // ========== 预约管理 ==========

    /**
     * 设置预约开启
     *
     * @param config 预约配置
     */
    public void setSchedule(ScheduleConfig config) {
        Logger.i(TAG, "Set schedule: " + config);
        // TODO: 保存到本地 + 同步云端
        // TODO: 设置定时器唤醒
    }

    /**
     * 取消预约
     */
    public void cancelSchedule() {
        Logger.i(TAG, "Cancel schedule");
        // TODO: 清除本地配置 + 同步云端
        // TODO: 取消定时器
    }

    // ========== 视频管理 ==========

    /**
     * 获取视频列表
     *
     * @param callback 回调
     */
    public void getVideoList(VideoListCallback callback) {
        // TODO: 从 StorageManager 查询
        Logger.d(TAG, "Get video list (TODO)");
    }

    /**
     * 删除视频
     *
     * @param videoId 视频 ID
     */
    public void deleteVideo(String videoId) {
        Logger.i(TAG, "Delete video: " + videoId);
        // TODO: 调用 StorageManager 删除
    }

    // ========== 云端同步 ==========

    /**
     * 同步视频元数据到云端
     */
    public void syncToCloud() {
        Logger.i(TAG, "Sync to cloud");
        // TODO: 调用 CloudAdapter
    }

    /**
     * 启动远程推流
     *
     * @param videoId 视频 ID
     */
    public void startRemoteStream(String videoId) {
        Logger.i(TAG, "Start remote stream: " + videoId);
        // TODO: 调用 StreamController
    }

    // ========== MVVM 支持方法 ==========

    /**
     * 启动哨兵模式 (MVVM接口)
     *
     * @param isRemote 是否远程触发
     * @return 是否成功
     */
    public boolean startSentryMode(boolean isRemote) {
        try {
            int source = isRemote ? SentryService.SOURCE_REMOTE : SentryService.SOURCE_LOCAL;
            startSentryService(source, SentryService.CMD_START);
            return true;
        } catch (Exception e) {
            Logger.e(TAG, "Failed to start sentry mode", e);
            return false;
        }
    }

    /**
     * 停止哨兵模式 (MVVM接口)
     *
     * @param isRemote 是否远程触发
     * @return 是否成功
     */
    public boolean stopSentryMode(boolean isRemote) {
        try {
            int source = isRemote ? SentryService.SOURCE_REMOTE : SentryService.SOURCE_LOCAL;
            startSentryService(source, SentryService.CMD_STOP);
            return true;
        } catch (Exception e) {
            Logger.e(TAG, "Failed to stop sentry mode", e);
            return false;
        }
    }

    /**
     * 注册状态观察者
     *
     * @param observer 观察者
     */
    public void observeState(StateObserver observer) {
        this.stateObserver = observer;
        Logger.i(TAG, "State observer registered");
        // TODO: 通过 AIDL 注册监听
    }

    /**
     * 是否正在录制
     *
     * @return 录制状态
     */
    public boolean isRecording() {
        // TODO: 通过 AIDL 查询 VideoManager 状态
        SentryState state = getCurrentState();
        return state == SentryState.ACTIVE;
    }

    /**
     * 获取视频数量
     *
     * @return 视频数量
     */
    public int getVideoCount() {
        // TODO: 通过 StorageManager 查询
        Logger.d(TAG, "Get video count (TODO)");
        return 0;
    }

    /**
     * 获取已用存储空间 (字节)
     *
     * @return 存储空间
     */
    public long getStorageUsed() {
        // TODO: 通过 StorageManager 查询
        Logger.d(TAG, "Get storage used (TODO)");
        return 0L;
    }

    /**
     * 获取最近事件时间
     *
     * @return 格式化时间字符串 "MM-dd HH:mm"
     */
    public String getLastEventTime() {
        // TODO: 从数据库或文件系统查询最新视频时间
        Logger.d(TAG, "Get last event time (TODO)");
        SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        return sdf.format(new Date());
    }

    /**
     * 删除所有视频
     *
     * @return 是否成功
     */
    public boolean deleteAllVideos() {
        try {
            Logger.i(TAG, "Delete all videos");
            // TODO: 调用 StorageManager.deleteAll()
            return true;
        } catch (Exception e) {
            Logger.e(TAG, "Failed to delete videos", e);
            return false;
        }
    }

    // ========== 回调接口 ==========

    public interface VideoListCallback {
        void onSuccess(Object videoList); // TODO: 定义视频列表数据结构
        void onError(String error);
    }

    /**
     * 预约配置
     */
    public static class ScheduleConfig {
        public boolean enabled;
        public boolean isDaily;  // 是否每日循环
        public int hour;         // 小时 (0-23)
        public int minute;       // 分钟 (0-59)

        @Override
        public String toString() {
            return "ScheduleConfig{enabled=" + enabled + ", isDaily=" + isDaily +
                    ", time=" + hour + ":" + minute + "}";
        }
    }
}
