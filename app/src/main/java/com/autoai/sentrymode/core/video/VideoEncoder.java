package com.autoai.sentrymode.core.video;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.os.Handler;
import android.view.Surface;

import com.autoai.sentrymode.utils.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * 视频编码器 - 基于 MediaCodec
 * <p>
 * 功能:
 * 1. Camera2 Surface 输入
 * 2. H.264 视频编码
 * 3. 输出编码帧到回调
 * 4. 提供 MediaFormat 给 MediaMuxer
 * <p>
 * 工作流程:
 * Camera2 → Surface → MediaCodec (编码) → VideoFrame (回调)
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoEncoder {
    private static final String TAG = "VideoEncoder";

    // 编码配置
    private static final String MIME_TYPE = MediaFormat.MIMETYPE_VIDEO_AVC; // H.264
    private static final int VIDEO_WIDTH = 1920;
    private static final int VIDEO_HEIGHT = 1080;
    private static final int VIDEO_BITRATE = 6 * 1024 * 1024; // 6 Mbps
    private static final int VIDEO_FRAME_RATE = 30;
    private static final int I_FRAME_INTERVAL = 1; // I帧间隔 (秒)

    // 颜色格式
    private static final int COLOR_FORMAT = MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface;

    // 超时配置
    private static final long TIMEOUT_USEC = 10000; // 10ms

    private final Handler handler;

    // 编码器状态
    private volatile MediaCodec encoder;
    private volatile Surface inputSurface;
    private volatile boolean isEncoding = false;
    private volatile MediaFormat outputFormat;

    // 帧输出回调
    private FrameCallback frameCallback;

    /**
    * 帧输出回调接口
    */
    public interface FrameCallback {
        /**
         * 编码帧输出
         *
         * @param frame 视频帧
         */
        void onFrameEncoded(VideoFrame frame);

        /**
         * 编码器错误
         *
         * @param error 错误信息
         */
        void onError(String error);

        /**
         * 输出格式已变更
         *
         * @param format MediaFormat
         */
        void onOutputFormatChanged(MediaFormat format);
    }

    /**
     * 构造函数
     *
     * @param handler 工作线程 Handler
     */
    public VideoEncoder(Handler handler) {
        this.handler = handler;

        Logger.i(TAG, "VideoEncoder initialized");
    }

    /**
     * 启动编码器
     *
     * @param callback 帧输出回调
     * @return true=启动成功, false=启动失败
     */
    public boolean start(FrameCallback callback) {
        Logger.i(TAG, "Start encoder");

        if (isEncoding) {
            Logger.w(TAG, "Already encoding");
            return false;
        }

        this.frameCallback = callback;

        try {
            // 创建 MediaFormat
            MediaFormat format = MediaFormat.createVideoFormat(MIME_TYPE, VIDEO_WIDTH, VIDEO_HEIGHT);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT, COLOR_FORMAT);
            format.setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE);
            format.setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FRAME_RATE);
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL);

            Logger.d(TAG, "MediaFormat: " + format);

            // 创建编码器
            encoder = MediaCodec.createEncoderByType(MIME_TYPE);
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);

            // 获取 Input Surface
            inputSurface = encoder.createInputSurface();

            // 启动编码器
            encoder.start();

            isEncoding = true;

            // 启动帧输出线程
            handler.post(frameOutputRunnable);

            Logger.i(TAG, "Encoder started");
            return true;

        } catch (IOException e) {
            Logger.e(TAG, "Failed to create encoder: " + e.getMessage());
            releaseEncoder();
            if (frameCallback != null) {
                frameCallback.onError("Failed to create encoder: " + e.getMessage());
            }
            return false;
        } catch (IllegalStateException e) {
            Logger.e(TAG, "Encoder illegal state: " + e.getMessage());
            releaseEncoder();
            if (frameCallback != null) {
                frameCallback.onError("Encoder error: " + e.getMessage());
            }
            return false;
        }
    }

    /**
     * 停止编码器
     */
    public void stop() {
        Logger.i(TAG, "Stop encoder");

        if (!isEncoding) {
            Logger.w(TAG, "Not encoding");
            return;
        }

        isEncoding = false;

        // 停止帧输出线程
        handler.removeCallbacks(frameOutputRunnable);

        // 发送结束信号
        if (encoder != null) {
            try {
                encoder.signalEndOfInputStream();
            } catch (IllegalStateException e) {
                Logger.e(TAG, "Failed to signal EOS: " + e.getMessage());
            }
        }

        // 等待并释放编码器
        handler.postDelayed(this::releaseEncoder, 100);

        Logger.i(TAG, "Encoder stopped");
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release VideoEncoder");
        stop();
    }

    /**
     * 获取 Input Surface
     *
     * @return Surface
     */
    public Surface getInputSurface() {
        return inputSurface;
    }

    /**
     * 获取输出格式
     *
     * @return MediaFormat
     */
    public MediaFormat getOutputFormat() {
        return outputFormat;
    }

    /**
     * 是否正在编码
     *
     * @return true=正在编码, false=未编码
     */
    public boolean isEncoding() {
        return isEncoding;
    }

    // ========== 内部方法 ==========

    /**
     * 帧输出线程
     */
    private final Runnable frameOutputRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isEncoding || encoder == null) {
                return;
            }

            try {
                // 获取输出缓冲区索引
                MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();
                int outputBufferIndex = encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_USEC);

                if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // 输出格式已变更
                    outputFormat = encoder.getOutputFormat();
                    Logger.i(TAG, "Output format changed: " + outputFormat);

                    if (frameCallback != null) {
                        frameCallback.onOutputFormatChanged(outputFormat);
                    }

                } else if (outputBufferIndex >= 0) {
                    // 获取输出数据
                    ByteBuffer outputBuffer = encoder.getOutputBuffer(outputBufferIndex);

                    if (outputBuffer != null && bufferInfo.size > 0) {
                        // 检查是否为编码数据 (非编解码器配置数据)
                        if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            // 创建 VideoFrame
                            VideoFrame frame = new VideoFrame(outputBuffer, bufferInfo);

                            // 回调输出
                            if (frameCallback != null) {
                                frameCallback.onFrameEncoded(frame);
                            }
                        }
                    }

                    // 释放输出缓冲区
                    encoder.releaseOutputBuffer(outputBufferIndex, false);

                    // 检查是否结束
                    if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        Logger.i(TAG, "Reached end of stream");
                        isEncoding = false;
                        return;
                    }
                }

            } catch (IllegalStateException e) {
                Logger.e(TAG, "Encoder error: " + e.getMessage());
                if (frameCallback != null) {
                    frameCallback.onError("Encoder error: " + e.getMessage());
                }
                isEncoding = false;
                return;
            }

            // 继续循环
            if (isEncoding) {
                handler.post(this);
            }
        }
    };

    /**
     * 释放编码器
     */
    private void releaseEncoder() {
        if (inputSurface != null) {
            inputSurface.release();
            inputSurface = null;
        }

        if (encoder != null) {
            try {
                encoder.stop();
                encoder.release();
            } catch (IllegalStateException e) {
                Logger.e(TAG, "Failed to release encoder: " + e.getMessage());
            } finally {
                encoder = null;
            }
        }

        outputFormat = null;
        frameCallback = null;
    }
}