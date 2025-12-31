package com.autoai.sentrymode.core.power;

import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.utils.Logger;

/**
 * 电源管理器
 * <p>
 * 负责高压控制和超时监控:
 * 1. 高压上电/断电 (HvController)
 * 2. 30s 超时监控
 * 3. 错误处理和回调
 * <p>
 * 注意: 整车网络唤醒由独立 T-Box 负责, ICC 不需要管理网络唤醒/休眠
 * <p>
 * 复用 legacy Filter 逻辑:
 * - RHighVoteConFilter → requestHvOn()
 * - RHighVoteDisConFilter → requestHvOff()
 *
 * @author ICC Team
 * @version 1.0
 */
public class PowerManager {
    private static final String TAG = "PowerManager";

    private final Context context;
    private final Handler handler;
    private final HvController hvController;

    /**
     * 高压回调接口
     */
    public interface HvCallback {
        /**
         * 高压就绪 (30s 内上电成功)
         */
        void onHvReady();

        /**
         * 高压失败 (超时或错误)
         *
         * @param reason 失败原因
         */
        void onHvFailed(String reason);
    }

    /**
     * 构造函数
     *
     * @param context 上下文
     * @param handler 工作线程 Handler
     */
    public PowerManager(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
        this.hvController = new HvController(context, handler);

        Logger.i(TAG, "PowerManager initialized (T-Box handles network wakeup)");
    }

    /**
     * 请求上高压
     * <p>
     * 执行流程:
     * 1. 请求上高压 (CdpHighVoteReq=CONNECT)
     * 2. 启动 30s 超时监控
     * 3. 等待高压状态变化回调
     * <p>
     * 注意: 网络唤醒由 T-Box 独立负责,不需要 ICC 干预
     *
     * @param callback 高压回调
     */
    public void requestHvOn(HvCallback callback) {
        Logger.i(TAG, "Request HV ON");

        handler.post(() -> {
            // 请求上高压 (带 30s 超时监控)
            hvController.requestConnect(new HvController.HvCallback() {
                @Override
                public void onConnected() {
                    Logger.i(TAG, "HV connected");
                    callback.onHvReady();
                }

                @Override
                public void onTimeout() {
                    Logger.e(TAG, "HV timeout after 30s");
                    callback.onHvFailed("HV timeout after 30s");
                }

                @Override
                public void onError(String error) {
                    Logger.e(TAG, "HV error: " + error);
                    callback.onHvFailed("HV error: " + error);
                }
            });
        });
    }

    /**
     * 请求下高压
     * <p>
     * 执行流程:
     * 1. 取消超时监控
     * 2. 请求断开高压 (CdpHighVoteReq=DISCONNECT)
     * <p>
     * 注意: 网络休眠由 T-Box 独立负责,不需要 ICC 干预
     */
    public void requestHvOff() {
        Logger.i(TAG, "Request HV OFF");

        handler.post(() -> {
            // Step 1: 取消高压监控
            hvController.cancelMonitoring();

            // Step 2: 请求断开高压
            boolean hvOk = hvController.requestDisconnect();
            if (!hvOk) {
                Logger.w(TAG, "HV disconnect request failed (ignore as per legacy logic)");
            }

            Logger.i(TAG, "HV OFF completed");
        });
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release PowerManager");

        handler.post(() -> {
            hvController.release();
        });
    }

    /**
     * 获取当前高压状态
     *
     * @return true=已连接, false=未连接
     */
    public boolean isHvConnected() {
        return hvController.isConnected();
    }
}