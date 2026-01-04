package com.autoai.sentrymode.ui.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.autoai.sentrymode.core.statemachine.SentryState;
import com.autoai.sentrymode.repository.SentryRepository;
import com.autoai.sentrymode.ui.model.SentryUiState;
import com.autoai.sentrymode.utils.Logger;

/**
 * 哨兵模式 ViewModel
 * <p>
 * 职责:
 * 1. 管理 UI 状态数据
 * 2. 响应用户操作
 * 3. 订阅 Repository 状态变化
 * 4. 提供 LiveData 供 Activity 观察
 * <p>
 * 设计原则:
 * - 不持有 Activity 引用
 * - 只暴露不可变 LiveData
 * - 所有业务逻辑委托给 Repository
 *
 * @author ICC Team
 * @version 1.0
 */
public class SentryViewModel extends AndroidViewModel {
    private static final String TAG = "SentryViewModel";

    private final SentryRepository repository;

    // LiveData - UI 状态
    private final MutableLiveData<SentryUiState> uiState = new MutableLiveData<>();

    // LiveData - 错误消息
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    // LiveData - Toast 消息
    private final MutableLiveData<String> toastMessage = new MutableLiveData<>();

    public SentryViewModel(@NonNull Application application) {
        super(application);

        // 初始化 Repository
        repository = SentryRepository.getInstance(application);

        // 设置初始状态
        uiState.setValue(SentryUiState.createInitial());

        // 订阅 Repository 状态变化
        repository.observeState(this::onStateChanged);

        Logger.i(TAG, "ViewModel initialized");
    }

    /**
     * 获取 UI 状态 LiveData
     */
    public LiveData<SentryUiState> getUiState() {
        return uiState;
    }

    /**
     * 获取错误消息 LiveData
     */
    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    /**
     * 获取 Toast 消息 LiveData
     */
    public LiveData<String> getToastMessage() {
        return toastMessage;
    }

    /**
     * 用户操作: 启动哨兵模式
     *
     * @param isRemote 是否远程触发
     */
    public void startSentryMode(boolean isRemote) {
        Logger.i(TAG, "User action: start sentry mode, remote=" + isRemote);

        boolean success = repository.startSentryMode(isRemote);
        if (success) {
            toastMessage.setValue("哨兵模式启动中...");
        } else {
            errorMessage.setValue("启动失败,请检查服务状态");
        }
    }

    /**
     * 用户操作: 停止哨兵模式
     *
     * @param isRemote 是否远程触发
     */
    public void stopSentryMode(boolean isRemote) {
        Logger.i(TAG, "User action: stop sentry mode, remote=" + isRemote);

        boolean success = repository.stopSentryMode(isRemote);
        if (success) {
            toastMessage.setValue("哨兵模式已停止");
        } else {
            errorMessage.setValue("停止失败,请检查服务状态");
        }
    }

    /**
     * 用户操作: 刷新视频列表
     */
    public void refreshVideoList() {
        Logger.i(TAG, "User action: refresh video list");

        // TODO: 实现视频列表刷新逻辑
        int videoCount = repository.getVideoCount();
        long storageUsed = repository.getStorageUsed();

        // 更新 UI 状态
        SentryUiState currentState = uiState.getValue();
        if (currentState != null) {
            uiState.setValue(new SentryUiState(
                    currentState.state,
                    currentState.isRecording,
                    videoCount,
                    storageUsed,
                    currentState.lastEventTime,
                    currentState.preArmedCountdown  // 保持原有倒计时值
            ));
        }
    }

    /**
     * 用户操作: 删除所有视频
     */
    public void deleteAllVideos() {
        Logger.i(TAG, "User action: delete all videos");

        boolean success = repository.deleteAllVideos();
        if (success) {
            toastMessage.setValue("视频已清空");
            refreshVideoList();
        } else {
            errorMessage.setValue("删除失败");
        }
    }

    /**
     * Repository 状态变化回调
     */
    private void onStateChanged(SentryState newState) {
        Logger.i(TAG, "State changed: " + newState);

        // 查询最新数据
        boolean isRecording = repository.isRecording();
        int videoCount = repository.getVideoCount();
        long storageUsed = repository.getStorageUsed();
        String lastEventTime = repository.getLastEventTime();

        // 获取预开启倒计时 (仅PRE_ARMED状态有效)
        long preArmedCountdown = 0;
        if (newState == SentryState.PRE_ARMED) {
            // TODO: 从 Repository 获取实际倒计时值
            preArmedCountdown = 60;  // 默认60秒
        }

        // 更新 UI 状态
        SentryUiState newUiState = new SentryUiState(
                newState,
                isRecording,
                videoCount,
                storageUsed,
                lastEventTime,
                preArmedCountdown
        );

        uiState.setValue(newUiState);

        // 根据状态变化显示提示
        switch (newState) {
            case ACTIVE:
                toastMessage.setValue("哨兵模式已激活");
                break;
            case INACTIVE:
                toastMessage.setValue("哨兵模式已停止");
                break;
            case PRE_ARMED:
                toastMessage.setValue("预备中,60秒后激活");
                break;
            case PAUSED:
                toastMessage.setValue("已暂停,15分钟后自动停止");
                break;
        }
    }

    /**
     * 清理资源
     */
    @Override
    protected void onCleared() {
        super.onCleared();
        Logger.i(TAG, "ViewModel cleared");
        // Repository 是单例,不需要清理
    }

    /**
     * 获取当前状态 (同步方法)
     */
    public SentryState getCurrentState() {
        SentryUiState state = uiState.getValue();
        return state != null ? state.state : SentryState.INIT;
    }

    /**
     * 是否正在录制
     */
    public boolean isRecording() {
        SentryUiState state = uiState.getValue();
        return state != null && state.isRecording;
    }
}
