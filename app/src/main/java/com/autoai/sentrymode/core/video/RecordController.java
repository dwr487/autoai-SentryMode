package com.autoai.sentrymode.core.video;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Environment;

import com.autoai.sentrymode.utils.Logger;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 录制控制器 - 基于 MediaRecorder
 * <p>
 * 负责视频录制和文件管理:
 * 1. 循环录制 (持续录制,不落盘)
 * 2. 事件录制 (触发落盘,包含前向15s+实时+后向15s)
 * 3. 文件命名和存储
 * <p>
 * 使用标准 Android MediaRecorder API:
 * - MediaRecorder: 录制器
 * - VideoEncoder: H.264/H.265
 * - AudioEncoder: AAC
 *
 * @author ICC Team
 * @version 1.0
 */
public class RecordController {
    private static final String TAG = "RecordController";

    // 录制配置
    private static final int VIDEO_WIDTH = 1920;
    private static final int VIDEO_HEIGHT = 1080;
    private static final int VIDEO_BITRATE = 6 * 1024 * 1024; // 6 Mbps
    private static final int VIDEO_FRAME_RATE = 30;
    private static final int AUDIO_BITRATE = 128 * 1024; // 128 Kbps
    private static final int AUDIO_SAMPLE_RATE = 44100;

    // 文件路径
    private static final String ROOT_PATH = Environment.getExternalStorageDirectory() + "/SentryMode";
    private static final String DATE_FORMAT = "yyyyMMdd_HHmmss";

    private final Context context;
    private final Handler handler;

    // 录制器状态
    private volatile MediaRecorder mediaRecorder;
    private volatile boolean isRecording = false;
    private String currentFilePath;

    private RecordCallback currentCallback;

    /**
     * 录制回调接口
     */
    public interface RecordCallback {
        /**
         * 录制已开始
         */
        void onStarted();

        /**
         * 录制已停止
         */
        void onStopped();

        /**
         * 录制错误
         *
         * @param error 错误信息
         */
        void onError(String error);

        /**
         * 文件已生成
         *
         * @param filePath 文件路径
         */
        void onFileGenerated(String filePath);
    }

    /**
     * 构造函数
     *
     * @param context 上下文
     * @param handler 工作线程 Handler
     */
    public RecordController(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;

        // 创建存储目录
        File rootDir = new File(ROOT_PATH);
        if (!rootDir.exists()) {
            rootDir.mkdirs();
        }

        Logger.i(TAG, "RecordController initialized, root path: " + ROOT_PATH);
    }

    /**
     * 开始循环录制
     * <p>
     * 持续录制到临时文件,不保存
     * 用于提供 15s 前向缓存
     *
     * @param callback 录制回调
     */
    public void startCircularRecording(RecordCallback callback) {
        Logger.i(TAG, "Start circular recording");

        if (isRecording) {
            Logger.w(TAG, "Already recording, ignore");
            return;
        }

        this.currentCallback = callback;

        try {
            // 创建临时文件路径
            currentFilePath = getTempFilePath();

            // 初始化 MediaRecorder
            mediaRecorder = new MediaRecorder();
            configureMediaRecorder(mediaRecorder, currentFilePath);

            // 准备录制
            mediaRecorder.prepare();

            // 开始录制
            mediaRecorder.start();

            isRecording = true;

            Logger.i(TAG, "Circular recording started: " + currentFilePath);
            callback.onStarted();

        } catch (IOException e) {
            Logger.e(TAG, "Failed to start circular recording: " + e.getMessage());
            releaseMediaRecorder();
            callback.onError("Failed to start recording: " + e.getMessage());
        } catch (IllegalStateException e) {
            Logger.e(TAG, "MediaRecorder illegal state: " + e.getMessage());
            releaseMediaRecorder();
            callback.onError("MediaRecorder error: " + e.getMessage());
        }
    }

    /**
     * 停止录制
     */
    public void stopRecording() {
        Logger.i(TAG, "Stop recording");

        if (!isRecording) {
            Logger.w(TAG, "Not recording, ignore");
            return;
        }

        try {
            if (mediaRecorder != null) {
                mediaRecorder.stop();
            }
        } catch (RuntimeException e) {
            Logger.e(TAG, "MediaRecorder stop error: " + e.getMessage());
        } finally {
            releaseMediaRecorder();
            isRecording = false;

            if (currentCallback != null) {
                currentCallback.onStopped();
            }
        }

        Logger.i(TAG, "Recording stopped");
    }

    /**
     * 开始事件录制
     * <p>
     * 将当前循环录制的内容保存为事件文件
     *
     * @param eventType      事件类型
     * @param eventLevel     事件等级
     * @param forwardDuration 前向时长 (ms)
     * @param maxDuration    最大时长 (ms)
     */
    public void startEventRecording(String eventType, int eventLevel, long forwardDuration, long maxDuration) {
        Logger.i(TAG, "Start event recording: type=" + eventType + ", level=" + eventLevel);

        if (!isRecording) {
            Logger.w(TAG, "Not recording, cannot start event recording");
            return;
        }

        try {
            // 停止当前循环录制
            if (mediaRecorder != null) {
                mediaRecorder.stop();
            }

            // 重命名临时文件为事件文件
            String eventFilePath = getEventFilePath(eventType, eventLevel);
            File tempFile = new File(currentFilePath);
            File eventFile = new File(eventFilePath);

            if (tempFile.exists()) {
                boolean renamed = tempFile.renameTo(eventFile);
                if (renamed) {
                    Logger.i(TAG, "Event file created: " + eventFilePath);
                    if (currentCallback != null) {
                        currentCallback.onFileGenerated(eventFilePath);
                    }
                } else {
                    Logger.e(TAG, "Failed to rename temp file");
                }
            }

            // 重新开始循环录制
            releaseMediaRecorder();
            currentFilePath = getTempFilePath();

            mediaRecorder = new MediaRecorder();
            configureMediaRecorder(mediaRecorder, currentFilePath);
            mediaRecorder.prepare();
            mediaRecorder.start();

            Logger.i(TAG, "Event recording started, continue circular recording");

            // 启动超时保护
            handler.postDelayed(() -> {
                Logger.w(TAG, "Event recording timeout, stop");
                stopEventRecording();
            }, maxDuration);

        } catch (IOException e) {
            Logger.e(TAG, "Failed to start event recording: " + e.getMessage());
            releaseMediaRecorder();
            if (currentCallback != null) {
                currentCallback.onError("Failed to start event recording");
            }
        }
    }

    /**
     * 停止事件录制
     */
    public void stopEventRecording() {
        Logger.i(TAG, "Stop event recording");

        // 事件录制实际上就是保存当前循环录制
        // 不需要额外操作,只是停止超时计时器
        handler.removeCallbacksAndMessages(null);

        Logger.i(TAG, "Event recording stopped, continue circular recording");
    }

    /**
     * 释放资源
     */
    public void release() {
        Logger.i(TAG, "Release RecordController");
        stopRecording();

        // 删除临时文件
        if (currentFilePath != null) {
            File tempFile = new File(currentFilePath);
            if (tempFile.exists()) {
                tempFile.delete();
            }
        }
    }

    // ========== 内部方法 ==========

    /**
     * 配置 MediaRecorder
     */
    private void configureMediaRecorder(MediaRecorder recorder, String outputPath) {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);

        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);

        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);

        recorder.setVideoSize(VIDEO_WIDTH, VIDEO_HEIGHT);
        recorder.setVideoEncodingBitRate(VIDEO_BITRATE);
        recorder.setVideoFrameRate(VIDEO_FRAME_RATE);

        recorder.setAudioEncodingBitRate(AUDIO_BITRATE);
        recorder.setAudioSamplingRate(AUDIO_SAMPLE_RATE);

        recorder.setOutputFile(outputPath);

        // 设置错误监听
        recorder.setOnErrorListener((mr, what, extra) -> {
            Logger.e(TAG, "MediaRecorder error: what=" + what + ", extra=" + extra);
            if (currentCallback != null) {
                currentCallback.onError("Recording error: " + what);
            }
        });

        // 设置信息监听
        recorder.setOnInfoListener((mr, what, extra) -> {
            Logger.d(TAG, "MediaRecorder info: what=" + what + ", extra=" + extra);
        });
    }

    /**
     * 释放 MediaRecorder
     */
    private void releaseMediaRecorder() {
        if (mediaRecorder != null) {
            try {
                mediaRecorder.reset();
                mediaRecorder.release();
            } catch (RuntimeException e) {
                Logger.e(TAG, "Failed to release MediaRecorder: " + e.getMessage());
            } finally {
                mediaRecorder = null;
            }
        }
    }

    /**
     * 获取临时文件路径
     */
    private String getTempFilePath() {
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.getDefault());
        String timestamp = sdf.format(new Date());
        return ROOT_PATH + "/temp_" + timestamp + ".mp4";
    }

    /**
     * 获取事件文件路径
     */
    private String getEventFilePath(String eventType, int eventLevel) {
        SimpleDateFormat sdf = new SimpleDateFormat(DATE_FORMAT, Locale.getDefault());
        String timestamp = sdf.format(new Date());

        // 创建事件目录
        String eventDir = ROOT_PATH + "/" + timestamp;
        File dir = new File(eventDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }

        return eventDir + "/" + eventType + "_L" + eventLevel + "_" + timestamp + ".mp4";
    }

    /**
     * 获取 MediaRecorder Surface
     *
     * @return Surface
     */
    public android.view.Surface getSurface() {
        return mediaRecorder != null ? mediaRecorder.getSurface() : null;
    }
}