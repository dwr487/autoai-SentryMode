package com.autoai.sentrymode.core.video;

import com.autoai.sentrymode.utils.Logger;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

/**
 * 循环缓存 - 15秒视频帧缓存
 * <p>
 * 功能:
 * 1. 内存中缓存最近 15 秒的已编码视频帧
 * 2. 包含 I 帧,确保可独立解码
 * 3. 超过 15 秒的旧帧自动淘汰
 * 4. 支持快照导出 (事件触发时)
 * <p>
 * 实现:
 * - LinkedList 存储帧数据 (FIFO)
 * - 按时间戳淘汰旧帧
 * - 确保至少保留一个 I 帧
 *
 * @author ICC Team
 * @version 1.0
 */
public class CircularBuffer {
    private static final String TAG = "CircularBuffer";

    // 缓存时长: 15 秒 (毫秒)
    private static final long BUFFER_DURATION_MS = 15 * 1000;

    // 帧缓存队列 (FIFO)
    private final LinkedList<VideoFrame> frames = new LinkedList<>();

    // 同步锁
    private final Object lock = new Object();

    // 统计信息
    private int totalFrames = 0;
    private int keyFrames = 0;
    private long totalBytes = 0;

    /**
     * 添加视频帧到缓存
     *
     * @param frame 视频帧
     */
    public void addFrame(VideoFrame frame) {
        synchronized (lock) {
            // 添加新帧
            frames.addLast(frame);
            totalFrames++;
            totalBytes += frame.getSize();

            if (frame.isKeyFrame()) {
                keyFrames++;
            }

            // 淘汰超过 15 秒的旧帧
            evictOldFrames();
        }
    }

    /**
     * 获取缓存快照 (用于事件录制)
     * <p>
     * 返回当前缓存中的所有帧副本
     *
     * @return 帧列表
     */
    public List<VideoFrame> snapshot() {
        synchronized (lock) {
            Logger.i(TAG, "Snapshot: " + frames.size() + " frames, " +
                    keyFrames + " key frames, " +
                    (totalBytes / 1024) + " KB");

            return new ArrayList<>(frames);
        }
    }

    /**
     * 清空缓存
     */
    public void clear() {
        synchronized (lock) {
            Logger.i(TAG, "Clear buffer: " + frames.size() + " frames");

            frames.clear();
            totalFrames = 0;
            keyFrames = 0;
            totalBytes = 0;
        }
    }

    /**
     * 获取缓存大小 (帧数)
     *
     * @return 帧数
     */
    public int getFrameCount() {
        synchronized (lock) {
            return frames.size();
        }
    }

    /**
     * 获取缓存时长 (毫秒)
     *
     * @return 时长
     */
    public long getBufferDurationMs() {
        synchronized (lock) {
            if (frames.isEmpty()) {
                return 0;
            }

            long firstTimestamp = frames.getFirst().getSystemTimestamp();
            long lastTimestamp = frames.getLast().getSystemTimestamp();

            return lastTimestamp - firstTimestamp;
        }
    }

    /**
     * 获取关键帧数量
     *
     * @return 关键帧数
     */
    public int getKeyFrameCount() {
        synchronized (lock) {
            return keyFrames;
        }
    }

    /**
     * 获取总字节数
     *
     * @return 字节数
     */
    public long getTotalBytes() {
        synchronized (lock) {
            return totalBytes;
        }
    }

    // ========== 内部方法 ==========

    /**
     * 淘汰超过 15 秒的旧帧
     * <p>
     * 保留策略:
     * 1. 保留最近 15 秒内的所有帧
     * 2. 确保至少保留一个关键帧
     */
    private void evictOldFrames() {
        if (frames.isEmpty()) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        long cutoffTime = currentTime - BUFFER_DURATION_MS;

        // 记录淘汰前的关键帧位置
        int firstKeyFrameIndex = findFirstKeyFrameIndex();

        // 从头部开始淘汰旧帧
        while (!frames.isEmpty()) {
            VideoFrame first = frames.getFirst();

            // 如果第一帧在 15 秒内,停止淘汰
            if (first.getSystemTimestamp() >= cutoffTime) {
                break;
            }

            // 如果这是唯一的关键帧,停止淘汰 (确保至少保留一个 I 帧)
            if (first.isKeyFrame() && keyFrames == 1) {
                Logger.d(TAG, "Keep last key frame at " +
                        (currentTime - first.getSystemTimestamp()) + "ms ago");
                break;
            }

            // 淘汰该帧
            frames.removeFirst();
            totalBytes -= first.getSize();

            if (first.isKeyFrame()) {
                keyFrames--;
            }
        }
    }

    /**
     * 查找第一个关键帧的索引
     *
     * @return 索引, -1 表示未找到
     */
    private int findFirstKeyFrameIndex() {
        for (int i = 0; i < frames.size(); i++) {
            if (frames.get(i).isKeyFrame()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 获取统计信息
     *
     * @return 统计字符串
     */
    public String getStats() {
        synchronized (lock) {
            return String.format(
                    "CircularBuffer: %d frames (%.2fs), %d key frames, %.2f MB",
                    frames.size(),
                    getBufferDurationMs() / 1000.0,
                    keyFrames,
                    totalBytes / (1024.0 * 1024.0)
            );
        }
    }
}