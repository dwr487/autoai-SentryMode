package com.autoai.sentrymode.core.video.desensitization;

import android.graphics.Bitmap;

/**
 * 单帧图片脱敏接口
 * <p>
 * 对接第三方SDK,实现人脸和车牌脱敏
 */
public interface IFrameDesensitizer {
    /**
     * 对单帧图像进行脱敏处理
     * <p>
     * 处理内容:
     * 1. 人脸检测与模糊/打码
     * 2. 车牌检测与模糊/打码
     *
     * @param frame 原始帧图像
     * @return 脱敏后的图像 (调用方负责回收)
     */
    Bitmap desensitizeFrame(Bitmap frame);

    /**
     * 释放资源
     */
    void release();
}