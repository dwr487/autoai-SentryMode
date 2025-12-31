package com.autoai.sentrymode.core.video;

import android.media.MediaCodec;

import java.nio.ByteBuffer;

/**
 * 视频帧数据结构
 * <p>
 * 存储已编码的视频帧数据,用于循环缓存
 * <p>
 * 包含:
 * - 帧数据 (ByteBuffer)
 * - 帧信息 (BufferInfo)
 * - 时间戳
 * - 是否为关键帧 (I帧)
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoFrame {
    // 帧数据
    private final byte[] data;

    // 帧大小
    private final int size;

    // 时间戳 (微秒)
    private final long presentationTimeUs;

    // 帧标志 (BUFFER_FLAG_KEY_FRAME 等)
    private final int flags;

    // 是否为关键帧 (I帧)
    private final boolean isKeyFrame;

    // 系统时间戳 (毫秒)
    private final long systemTimestamp;

    /**
     * 构造函数
     *
     * @param buffer       帧数据缓冲区
     * @param bufferInfo   帧信息
     */
    public VideoFrame(ByteBuffer buffer, MediaCodec.BufferInfo bufferInfo) {
        this.size = bufferInfo.size;
        this.data = new byte[size];

        // 复制帧数据到内存
        buffer.position(bufferInfo.offset);
        buffer.get(data, 0, size);

        this.presentationTimeUs = bufferInfo.presentationTimeUs;
        this.flags = bufferInfo.flags;
        this.isKeyFrame = (flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
        this.systemTimestamp = System.currentTimeMillis();
    }

    /**
     * 获取帧数据
     *
     * @return 帧数据数组
     */
    public byte[] getData() {
        return data;
    }

    /**
     * 获取帧大小
     *
     * @return 字节数
     */
    public int getSize() {
        return size;
    }

    /**
     * 获取呈现时间戳 (微秒)
     *
     * @return 时间戳
     */
    public long getPresentationTimeUs() {
        return presentationTimeUs;
    }

    /**
     * 获取帧标志
     *
     * @return 标志位
     */
    public int getFlags() {
        return flags;
    }

    /**
     * 是否为关键帧 (I帧)
     *
     * @return true=关键帧, false=非关键帧
     */
    public boolean isKeyFrame() {
        return isKeyFrame;
    }

    /**
     * 获取系统时间戳 (毫秒)
     *
     * @return 时间戳
     */
    public long getSystemTimestamp() {
        return systemTimestamp;
    }

    /**
     * 重建 BufferInfo
     *
     * @return BufferInfo
     */
    public MediaCodec.BufferInfo toBufferInfo() {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        info.set(0, size, presentationTimeUs, flags);
        return info;
    }

    @Override
    public String toString() {
        return "VideoFrame{" +
                "size=" + size +
                ", presentationTimeUs=" + presentationTimeUs +
                ", isKeyFrame=" + isKeyFrame +
                ", systemTimestamp=" + systemTimestamp +
                '}';
    }
}