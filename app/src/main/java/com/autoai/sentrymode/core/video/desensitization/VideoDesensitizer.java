package com.autoai.sentrymode.core.video.desensitization;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Handler;
import android.os.Looper;

import com.autoai.sentrymode.utils.Logger;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * 视频脱敏处理器
 * <p>
 * ICC架构设计:
 * - 解码MP4视频 → 逐帧脱敏 → 重新编码
 * - 支持高通8155硬件加速
 * - 支持进度回调
 * - 线程安全
 *
 * 处理流程:
 * 1. MediaExtractor解封装MP4
 * 2. MediaCodec解码视频流
 * 3. 转换Image为Bitmap
 * 4. 调用IFrameDesensitizer脱敏
 * 5. MediaCodec重新编码
 * 6. MediaMuxer封装为MP4
 *
 * 性能优化:
 * - 使用硬件编解码器
 * - 批量处理减少overhead
 * - 及时释放Bitmap避免OOM
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoDesensitizer {
    private static final String TAG = "VideoDesensitizer";

    // 编码参数
    private static final String MIME_TYPE_VIDEO = "video/avc";
    private static final int DEFAULT_FRAME_RATE = 30;
    private static final int I_FRAME_INTERVAL = 1;
    private static final int DEQUEUE_TIMEOUT_US = 10000;

    private final Context context;
    private final IFrameDesensitizer frameDesensitizer;
    private final Handler mainHandler;

    // 处理状态
    private volatile boolean isCancelled = false;

    /**
     * 进度回调接口
     */
    public interface ProgressCallback {
        /**
         * 进度更新
         *
         * @param progress 进度 0.0-1.0
         */
        void onProgress(float progress);

        /**
         * 处理完成
         *
         * @param outputPath 输出文件路径
         */
        void onComplete(String outputPath);

        /**
         * 处理失败
         *
         * @param error 错误信息
         */
        void onError(String error);
    }

    /**
     * 构造函数
     *
     * @param context           上下文
     * @param frameDesensitizer 帧脱敏器
     */
    public VideoDesensitizer(Context context, IFrameDesensitizer frameDesensitizer) {
        this.context = context.getApplicationContext();
        this.frameDesensitizer = frameDesensitizer;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    /**
     * 处理视频文件
     * <p>
     * 注意: 此方法会阻塞,建议在后台线程调用
     *
     * @param inputPath  输入文件路径
     * @param outputPath 输出文件路径
     * @param callback   进度回调 (回调在主线程)
     */
    public void processVideo(String inputPath, String outputPath, ProgressCallback callback) {
        Logger.i(TAG, "Start processing video: " + inputPath + " -> " + outputPath);

        MediaExtractor extractor = null;
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        MediaMuxer muxer = null;

        try {
            // 1. 初始化Extractor
            extractor = new MediaExtractor();
            extractor.setDataSource(inputPath);

            int videoTrackIndex = selectVideoTrack(extractor);
            if (videoTrackIndex < 0) {
                throw new IOException("No video track found in " + inputPath);
            }

            extractor.selectTrack(videoTrackIndex);
            MediaFormat inputFormat = extractor.getTrackFormat(videoTrackIndex);

            // 2. 获取视频参数
            int width = inputFormat.getInteger(MediaFormat.KEY_WIDTH);
            int height = inputFormat.getInteger(MediaFormat.KEY_HEIGHT);
            int bitrate = estimateBitrate(inputFormat, width, height);
            int frameRate = inputFormat.containsKey(MediaFormat.KEY_FRAME_RATE) ?
                    inputFormat.getInteger(MediaFormat.KEY_FRAME_RATE) : DEFAULT_FRAME_RATE;

            Logger.d(TAG, String.format("Video params: %dx%d, bitrate=%d, fps=%d",
                    width, height, bitrate, frameRate));

            // 3. 创建解码器
            String mimeType = inputFormat.getString(MediaFormat.KEY_MIME);
            decoder = MediaCodec.createDecoderByType(mimeType);
            decoder.configure(inputFormat, null, null, 0);
            decoder.start();

            // 4. 创建编码器
            MediaFormat outputFormat = createEncoderFormat(width, height, bitrate, frameRate);
            encoder = MediaCodec.createEncoderByType(MIME_TYPE_VIDEO);
            encoder.configure(outputFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            encoder.start();

            // 5. 创建Muxer
            muxer = new MediaMuxer(outputPath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            // 6. 处理视频帧
            long totalFrames = estimateFrameCount(extractor, frameRate);
            processVideoFrames(extractor, decoder, encoder, muxer, totalFrames, callback);

            // 7. 完成回调
            notifyComplete(callback, outputPath);

        } catch (Exception e) {
            Logger.e(TAG, "Video processing failed: " + e.getMessage(), e);
            notifyError(callback, e.getMessage());

            // 删除不完整的输出文件
            new File(outputPath).delete();

        } finally {
            // 8. 释放资源
            releaseResources(extractor, decoder, encoder, muxer);
        }
    }

    /**
     * 取消处理
     */
    public void cancel() {
        Logger.i(TAG, "Cancel video processing");
        isCancelled = true;
    }

    // ========== 核心处理逻辑 ==========

    /**
     * 处理视频帧
     */
    private void processVideoFrames(MediaExtractor extractor,
                                     MediaCodec decoder,
                                     MediaCodec encoder,
                                     MediaMuxer muxer,
                                     long totalFrames,
                                     ProgressCallback callback) throws IOException {

        MediaCodec.BufferInfo decoderBufferInfo = new MediaCodec.BufferInfo();
        MediaCodec.BufferInfo encoderBufferInfo = new MediaCodec.BufferInfo();

        boolean decoderDone = false;
        boolean encoderDone = false;
        boolean muxerStarted = false;
        int videoTrackIndex = -1;
        long processedFrames = 0;

        while (!encoderDone && !isCancelled) {
            // 1. 送数据到解码器
            if (!decoderDone) {
                int inputBufferIndex = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US);
                if (inputBufferIndex >= 0) {
                    ByteBuffer inputBuffer = decoder.getInputBuffer(inputBufferIndex);
                    int sampleSize = extractor.readSampleData(inputBuffer, 0);

                    if (sampleSize < 0) {
                        decoder.queueInputBuffer(inputBufferIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        decoderDone = true;
                    } else {
                        long presentationTimeUs = extractor.getSampleTime();
                        decoder.queueInputBuffer(inputBufferIndex, 0, sampleSize,
                                presentationTimeUs, 0);
                        extractor.advance();
                    }
                }
            }

            // 2. 从解码器获取解码后的帧
            int outputBufferIndex = decoder.dequeueOutputBuffer(decoderBufferInfo, DEQUEUE_TIMEOUT_US);
            if (outputBufferIndex >= 0) {
                boolean doRender = (decoderBufferInfo.size != 0);

                if (doRender) {
                    // 获取解码后的Image
                    Image image = decoder.getOutputImage(outputBufferIndex);
                    if (image != null) {
                        try {
                            // 转换为Bitmap并脱敏
                            Bitmap originalBitmap = imageToBitmap(image);
                            Bitmap desensitizedBitmap = frameDesensitizer.desensitizeFrame(originalBitmap);

                            // 送入编码器
                            feedBitmapToEncoder(encoder, desensitizedBitmap,
                                    decoderBufferInfo.presentationTimeUs);

                            // 回收Bitmap
                            originalBitmap.recycle();
                            if (desensitizedBitmap != originalBitmap) {
                                desensitizedBitmap.recycle();
                            }

                            processedFrames++;

                            // 进度回调
                            if (totalFrames > 0 && processedFrames % 10 == 0) {
                                float progress = (float) processedFrames / totalFrames;
                                notifyProgress(callback, progress);
                            }

                        } finally {
                            image.close();
                        }
                    }
                }

                decoder.releaseOutputBuffer(outputBufferIndex, false);

                if ((decoderBufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    encoder.signalEndOfInputStream();
                }
            }

            // 3. 从编码器获取编码后的数据
            outputBufferIndex = encoder.dequeueOutputBuffer(encoderBufferInfo, DEQUEUE_TIMEOUT_US);
            if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (muxerStarted) {
                    throw new RuntimeException("Format changed twice");
                }
                MediaFormat newFormat = encoder.getOutputFormat();
                videoTrackIndex = muxer.addTrack(newFormat);
                muxer.start();
                muxerStarted = true;
                Logger.d(TAG, "Muxer started");

            } else if (outputBufferIndex >= 0) {
                ByteBuffer encodedData = encoder.getOutputBuffer(outputBufferIndex);

                if ((encoderBufferInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    if (muxerStarted && encodedData != null) {
                        muxer.writeSampleData(videoTrackIndex, encodedData, encoderBufferInfo);
                    }
                }

                encoder.releaseOutputBuffer(outputBufferIndex, false);

                if ((encoderBufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    encoderDone = true;
                    Logger.d(TAG, "Encoder done");
                }
            }
        }

        Logger.i(TAG, "Processed " + processedFrames + " frames");
    }

    // ========== 辅助方法 ==========

    /**
     * 选择视频轨道
     */
    private int selectVideoTrack(MediaExtractor extractor) {
        int numTracks = extractor.getTrackCount();
        for (int i = 0; i < numTracks; i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("video/")) {
                Logger.d(TAG, "Selected video track " + i + ": " + mime);
                return i;
            }
        }
        return -1;
    }

    /**
     * 估算码率
     */
    private int estimateBitrate(MediaFormat format, int width, int height) {
        if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
            return format.getInteger(MediaFormat.KEY_BIT_RATE);
        }
        // 估算: width * height * fps * 码率系数
        return width * height * DEFAULT_FRAME_RATE / 10;
    }

    /**
     * 估算帧数
     */
    private long estimateFrameCount(MediaExtractor extractor, int frameRate) {
        MediaFormat format = extractor.getTrackFormat(0);
        if (format.containsKey(MediaFormat.KEY_DURATION)) {
            long durationUs = format.getLong(MediaFormat.KEY_DURATION);
            return durationUs * frameRate / 1000000;
        }
        return 0;
    }

    /**
     * 创建编码器格式
     */
    private MediaFormat createEncoderFormat(int width, int height, int bitrate, int frameRate) {
        MediaFormat format = MediaFormat.createVideoFormat(MIME_TYPE_VIDEO, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, frameRate);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL);

        // 高通8155硬件加速配置
        format.setInteger(MediaFormat.KEY_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AVCProfileHigh);
        format.setInteger(MediaFormat.KEY_LEVEL,
                MediaCodecInfo.CodecProfileLevel.AVCLevel42);

        return format;
    }

    /**
     * Image转Bitmap
     */
    private Bitmap imageToBitmap(Image image) {
        // 获取YUV数据
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer yBuffer = planes[0].getBuffer();
        ByteBuffer uBuffer = planes[1].getBuffer();
        ByteBuffer vBuffer = planes[2].getBuffer();

        int ySize = yBuffer.remaining();
        int uSize = uBuffer.remaining();
        int vSize = vBuffer.remaining();

        byte[] nv21 = new byte[ySize + uSize + vSize];

        // YUV_420_888 转 NV21
        yBuffer.get(nv21, 0, ySize);
        vBuffer.get(nv21, ySize, vSize);
        uBuffer.get(nv21, ySize + vSize, uSize);

        // NV21 转 Bitmap
        android.graphics.YuvImage yuvImage = new android.graphics.YuvImage(
                nv21, android.graphics.ImageFormat.NV21,
                image.getWidth(), image.getHeight(), null);

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        yuvImage.compressToJpeg(
                new android.graphics.Rect(0, 0, image.getWidth(), image.getHeight()),
                100, out);

        byte[] imageBytes = out.toByteArray();
        return android.graphics.BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length);
    }

    /**
     * 将Bitmap送入编码器
     * <p>
     * Bitmap → YUV420 → MediaCodec 输入缓冲区
     */
    private void feedBitmapToEncoder(MediaCodec encoder, Bitmap bitmap, long presentationTimeUs)
            throws IOException {
        int inputBufferIndex = encoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US);
        if (inputBufferIndex < 0) {
            Logger.w(TAG, "No input buffer available for encoder");
            return;
        }

        ByteBuffer inputBuffer = encoder.getInputBuffer(inputBufferIndex);
        if (inputBuffer == null) {
            Logger.e(TAG, "Encoder input buffer is null");
            return;
        }

        // 转换 Bitmap 到 YUV420 格式
        byte[] yuvData = bitmapToYuv420(bitmap);

        // 将YUV数据写入输入缓冲区
        inputBuffer.clear();
        inputBuffer.put(yuvData);

        // 提交到编码器
        encoder.queueInputBuffer(inputBufferIndex, 0, yuvData.length,
                presentationTimeUs, 0);
    }

    /**
     * Bitmap转YUV420格式
     * <p>
     * YUV420格式布局:
     * - Y平面: width * height
     * - U平面: width/2 * height/2
     * - V平面: width/2 * height/2
     */
    private byte[] bitmapToYuv420(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();

        int[] argb = new int[width * height];
        bitmap.getPixels(argb, 0, width, 0, 0, width, height);

        int ySize = width * height;
        int uvSize = width * height / 4;
        byte[] yuv = new byte[ySize + uvSize * 2];

        int yIndex = 0;
        int uvIndex = ySize;

        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                int index = j * width + i;
                int R = (argb[index] >> 16) & 0xFF;
                int G = (argb[index] >> 8) & 0xFF;
                int B = argb[index] & 0xFF;

                // RGB to YUV conversion (ITU-R BT.601)
                int Y = ((66 * R + 129 * G + 25 * B + 128) >> 8) + 16;
                int U = ((-38 * R - 74 * G + 112 * B + 128) >> 8) + 128;
                int V = ((112 * R - 94 * G - 18 * B + 128) >> 8) + 128;

                // Y平面
                yuv[yIndex++] = (byte) Math.max(0, Math.min(255, Y));

                // UV平面 (每2x2像素采样一次)
                if (j % 2 == 0 && i % 2 == 0) {
                    yuv[uvIndex++] = (byte) Math.max(0, Math.min(255, U));
                    yuv[uvIndex++] = (byte) Math.max(0, Math.min(255, V));
                }
            }
        }

        return yuv;
    }

    // ========== 回调通知 ==========

    private void notifyProgress(ProgressCallback callback, float progress) {
        if (callback != null) {
            mainHandler.post(() -> callback.onProgress(progress));
        }
    }

    private void notifyComplete(ProgressCallback callback, String outputPath) {
        if (callback != null) {
            mainHandler.post(() -> callback.onComplete(outputPath));
        }
    }

    private void notifyError(ProgressCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    // ========== 资源释放 ==========

    private void releaseResources(MediaExtractor extractor,
                                   MediaCodec decoder,
                                   MediaCodec encoder,
                                   MediaMuxer muxer) {
        if (extractor != null) {
            try {
                extractor.release();
            } catch (Exception e) {
                Logger.e(TAG, "Failed to release extractor", e);
            }
        }

        if (decoder != null) {
            try {
                decoder.stop();
                decoder.release();
            } catch (Exception e) {
                Logger.e(TAG, "Failed to release decoder", e);
            }
        }

        if (encoder != null) {
            try {
                encoder.stop();
                encoder.release();
            } catch (Exception e) {
                Logger.e(TAG, "Failed to release encoder", e);
            }
        }

        if (muxer != null) {
            try {
                muxer.stop();
                muxer.release();
            } catch (Exception e) {
                Logger.e(TAG, "Failed to release muxer", e);
            }
        }
    }
}
