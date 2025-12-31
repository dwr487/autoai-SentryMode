package com.autoai.sentrymode.core.power;

import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.utils.Logger;

/**
 * 高压控制器
 * <p>
 * 负责高压上电/断电和状态监控:
 * 1. 请求上高压 (CdpHighVoteReq=CONNECT)
 * 2. 请求下高压 (CdpHighVoteReq=DISCONNECT)
 * 3. 监听高压状态变化 (VehiclePowerStateListener)
 * 4. 30s 超时监控
 * <p>
 * 复用 legacy 逻辑:
 * - RHighVoteConFilter: setCdpHighVoteReq(REQ_CONNECT) + 监听状态变化
 * - ScheduledHighVoteRunner: 30s 超时监控
 * - RHighVoteDisConFilter: setCdpHighVoteReq(REQ_DIS_CONNECT)
 *
 * @author ICC Team
 * @version 1.0
 */
public class HvController {
    private static final String TAG = "HvController";

    // 高压状态常量 (复用 SentryConstant.HighVoteConStatus)
    private static final int HV_DISCONNECTED = 0;
    private static final int HV_CONNECTED = 1;

    // 高压请求常量 (复用 SentryConstant.ReqHighVoteConStatus)
    private static final int REQ_CONNECT = 1;
    private static final int REQ_DISCONNECT = 0;

    // 超时时间: 30 秒
    private static final long HV_TIMEOUT_MS = 30 * 1000;

    private final Context context;
    private final Handler handler;
    private final Object lock = new Object();

    // 状态管理
    private int currentHvState = HV_DISCONNECTED;
    private HvCallback currentCallback;
    private Runnable timeoutRunnable;

    /**
     * 高压回调接口
     */
    public interface HvCallback {
        /**
         * 高压已连接
         */
        void onConnected();

        /**
         * 高压超时 (30s 未连接)
         */
        void onTimeout();

        /**
         * 高压错误
         *
         * @param error 错误信息
         */
        void onError(String error);
    }

    /**
     * 构造函数
     *
     * @param context 上下文
     * @param handler 工作线程 Handler
     */
    public HvController(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;

        // TODO: 注册高压状态监听器
        // CarBizServiceManager.getInstance().regVehiclePowerStateListener(this);

        Logger.i(TAG, "HvController initialized");
    }

    /**
     * 请求连接高压
     * <p>
     * 逻辑:
     * 1. 检查当前高压状态,如果已连接则直接回调成功
     * 2. 调用 setCdpHighVoteReq(REQ_CONNECT)
     * 3. 启动 30s 超时监控
     * 4. 监听高压状态变化回调
     *
     * @param callback 高压回调
     */
    public void requestConnect(HvCallback callback) {
        synchronized (lock) {
            Logger.i(TAG, "Request HV connect, current state: " + currentHvState);

            // 保存回调
            this.currentCallback = callback;

            // 检查当前高压状态
            boolean isConnected = getHighVoltageStatus();
            if (isConnected) {
                Logger.i(TAG, "HV already connected, callback immediately");
                notifyConnected();
                return;
            }

            // 请求上高压
            boolean result = requestHighVoltage(REQ_CONNECT);
            Logger.i(TAG, "requestHighVoltage(CONNECT) result: " + result);

            if (!result) {
                Logger.e(TAG, "Failed to request HV connect");
                notifyError("requestHighVoltage failed");
                return;
            }

            // 启动超时监控
            startTimeoutMonitoring();
        }
    }

    /**
     * 请求断开高压
     *
     * @return true=请求成功, false=请求失败
     */
    public boolean requestDisconnect() {
        synchronized (lock) {
            Logger.i(TAG, "Request HV disconnect");

            // 取消监控
            cancelMonitoring();

            // 请求下高压
            boolean result = requestHighVoltage(REQ_DISCONNECT);
            Logger.i(TAG, "requestHighVoltage(DISCONNECT) result: " + result);

            // 更新状态
            currentHvState = HV_DISCONNECTED;

            return result;
        }
    }

    /**
     * 取消监控
     */
    public void cancelMonitoring() {
        synchronized (lock) {
            Logger.i(TAG, "Cancel HV monitoring");

            // 移除超时任务
            if (timeoutRunnable != null) {
                handler.removeCallbacks(timeoutRunnable);
                timeoutRunnable = null;
            }

            // 清空回调
            currentCallback = null;
        }
    }

    /**
     * 释放资源
     */
    public void release() {
        synchronized (lock) {
            Logger.i(TAG, "Release HvController");

            // 取消监控
            cancelMonitoring();

            // TODO: 取消注册监听器
            // CarBizServiceManager.getInstance().unRegVehiclePowerStateListener(this);
        }
    }

    /**
     * 获取当前高压状态
     *
     * @return true=已连接, false=未连接
     */
    public boolean isConnected() {
        synchronized (lock) {
            return currentHvState == HV_CONNECTED;
        }
    }

    // ========== 内部方法 ==========

    /**
     * 启动超时监控
     */
    private void startTimeoutMonitoring() {
        Logger.i(TAG, "Start HV timeout monitoring (30s)");

        // 创建超时任务
        timeoutRunnable = () -> {
            synchronized (lock) {
                Logger.e(TAG, "HV timeout after 30s");
                notifyTimeout();
            }
        };

        // 延迟 30 秒执行
        handler.postDelayed(timeoutRunnable, HV_TIMEOUT_MS);
    }

    /**
     * 高压状态变化回调 (由 VehiclePowerStateListener 调用)
     * <p>
     * 对应 legacy RHighVoteConFilter.onHighVotePowerConStsChanged()
     *
     * @param state 新状态
     */
    public void onHighVotePowerConStsChanged(int state) {
        synchronized (lock) {
            Logger.i(TAG, "onHighVotePowerConStsChanged: " + state);

            // 防止重复回调
            if (currentHvState == state) {
                Logger.d(TAG, "State unchanged, ignore");
                return;
            }

            // 更新状态
            currentHvState = state;

            // 如果变为已连接,则通知成功
            if (state == HV_CONNECTED) {
                Logger.i(TAG, "HV connected");
                notifyConnected();
            }
        }
    }

    // ========== 回调通知 ==========

    private void notifyConnected() {
        // 取消超时任务
        if (timeoutRunnable != null) {
            handler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }

        // 通知回调
        if (currentCallback != null) {
            handler.post(() -> {
                if (currentCallback != null) {
                    currentCallback.onConnected();
                    currentCallback = null;
                }
            });
        }
    }

    private void notifyTimeout() {
        // 清空超时任务
        timeoutRunnable = null;

        // 通知回调
        if (currentCallback != null) {
            handler.post(() -> {
                if (currentCallback != null) {
                    currentCallback.onTimeout();
                    currentCallback = null;
                }
            });
        }
    }

    private void notifyError(String error) {
        // 取消超时任务
        if (timeoutRunnable != null) {
            handler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }

        // 通知回调
        if (currentCallback != null) {
            handler.post(() -> {
                if (currentCallback != null) {
                    currentCallback.onError(error);
                    currentCallback = null;
                }
            });
        }
    }

    // ========== HAL 调用 (TODO: 集成真实 HAL) ==========

    /**
     * 设置高压请求
     * <p>
     * 对应 legacy: SentryUtil.setCdpHighVoteReq()
     *
     * @param mode REQ_CONNECT 或 REQ_DISCONNECT
     * @return true=成功, false=失败
     */
    private boolean requestHighVoltage(int mode) {
        Logger.d(TAG, "requestHighVoltage: " + mode);

        // TODO: 调用真实 HAL
        // return CarBizServiceManager.getInstance().setCdpHighVoteReq(mode);

        // 临时实现: 总是返回成功
        return true;
    }

    /**
     * 获取高压连接状态
     * <p>
     * 对应 legacy: SentryUtil.getHighVoteConSts()
     *
     * @return true=已连接, false=未连接
     */
    private boolean getHighVoltageStatus() {
        Logger.d(TAG, "getHighVoteConSts");

        // TODO: 调用真实 HAL
        // CarBizServiceManager manager = CarBizServiceManager.getInstance();
        // return manager.getHighVotePowerConSts() == HV_CONNECTED;

        // TODO: 临时实现: 返回当前状态
        return true; //currentHvState == HV_CONNECTED;
    }
}