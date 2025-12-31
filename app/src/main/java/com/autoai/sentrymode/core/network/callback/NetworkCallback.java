package com.autoai.sentrymode.core.network.callback;

/**
 * 统一网络回调接口
 * ICC 合规: 线程安全、异常处理
 */
public interface NetworkCallback<T> {
    /**
     * 请求成功
     * @param data 返回数据
     */
    void onSuccess(T data);

    /**
     * 请求失败
     * @param error 错误信息
     */
    void onFailure(String error);

    /**
     * 进度更新 (可选,默认空实现)
     * @param progress 进度 0-100
     */
    default void onProgress(int progress) {
        // 默认不处理
    }
}