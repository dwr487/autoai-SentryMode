package com.autoai.sentrymode.core.storage;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 视频文件数据模型
 * <p>
 * 封装视频文件信息:
 * - 文件路径
 * - 文件大小
 * - 创建时间
 * - 事件类型
 * - 缩略图路径
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoItem implements Comparable<VideoItem> {
    private final String id;              // 视频ID (文件名)
    private final String filePath;        // 完整文件路径
    private final long fileSize;          // 文件大小 (字节)
    private final long timestamp;         // 创建时间戳 (毫秒)
    private final String eventType;       // 事件类型 (INTRUSION/COLLISION等)
    private String thumbnailPath;         // 缩略图路径 (可选)
    private boolean isSelected;           // 是否被选中 (用于批量删除)

    /**
     * 事件类型常量
     */
    public static class EventType {
        public static final String MANUAL = "MANUAL";           // 手动录制
        public static final String SCHEDULED = "SCHEDULED";     // 预约录制
        public static final String INTRUSION = "INTRUSION";     // 入侵检测
        public static final String COLLISION = "COLLISION";     // 碰撞检测
        public static final String ABNORMAL_SOUND = "ABNORMAL_SOUND"; // 异响检测
        public static final String THEFT = "THEFT";             // 盗窃检测
        public static final String UNKNOWN = "UNKNOWN";         // 未知类型
    }

    public VideoItem(String id, String filePath, long fileSize, long timestamp, String eventType) {
        this.id = id;
        this.filePath = filePath;
        this.fileSize = fileSize;
        this.timestamp = timestamp;
        this.eventType = eventType != null ? eventType : EventType.UNKNOWN;
        this.isSelected = false;
    }

    /**
     * 从文件创建VideoItem
     */
    public static VideoItem fromFile(File file) {
        String fileName = file.getName();
        String id = fileName.replace(".mp4", "");

        // 从文件名解析事件类型 (格式: sentry_EVENTTYPE_timestamp.mp4)
        String eventType = EventType.UNKNOWN;
        if (fileName.contains("_")) {
            String[] parts = fileName.split("_");
            if (parts.length >= 2) {
                eventType = parts[1].toUpperCase();
            }
        }

        return new VideoItem(
                id,
                file.getAbsolutePath(),
                file.length(),
                file.lastModified(),
                eventType
        );
    }

    // ========== Getters ==========

    public String getId() {
        return id;
    }

    public String getFilePath() {
        return filePath;
    }

    public long getFileSize() {
        return fileSize;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getEventType() {
        return eventType;
    }

    public String getThumbnailPath() {
        return thumbnailPath;
    }

    public void setThumbnailPath(String thumbnailPath) {
        this.thumbnailPath = thumbnailPath;
    }

    public boolean isSelected() {
        return isSelected;
    }

    public void setSelected(boolean selected) {
        isSelected = selected;
    }

    // ========== 辅助方法 ==========

    /**
     * 获取格式化文件大小
     */
    public String getFormattedSize() {
        if (fileSize < 1024) {
            return fileSize + " B";
        } else if (fileSize < 1024 * 1024) {
            return String.format(Locale.getDefault(), "%.1f KB", fileSize / 1024.0);
        } else if (fileSize < 1024 * 1024 * 1024) {
            return String.format(Locale.getDefault(), "%.1f MB", fileSize / (1024.0 * 1024));
        } else {
            return String.format(Locale.getDefault(), "%.2f GB", fileSize / (1024.0 * 1024 * 1024));
        }
    }

    /**
     * 获取格式化时间
     */
    public String getFormattedTime() {
        SimpleDateFormat sdf = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault());
        return sdf.format(new Date(timestamp));
    }

    /**
     * 获取格式化日期
     */
    public String getFormattedDate() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        return sdf.format(new Date(timestamp));
    }

    /**
     * 获取事件类型中文描述
     */
    public String getEventTypeDescription() {
        switch (eventType) {
            case EventType.MANUAL:
                return "手动录制";
            case EventType.SCHEDULED:
                return "预约录制";
            case EventType.INTRUSION:
                return "入侵检测";
            case EventType.COLLISION:
                return "碰撞检测";
            case EventType.ABNORMAL_SOUND:
                return "异响检测";
            case EventType.THEFT:
                return "盗窃检测";
            default:
                return "未知事件";
        }
    }

    /**
     * 获取文件名
     */
    public String getFileName() {
        return new File(filePath).getName();
    }

    /**
     * 检查文件是否存在
     */
    public boolean exists() {
        return new File(filePath).exists();
    }

    /**
     * 删除文件
     */
    public boolean delete() {
        File file = new File(filePath);
        boolean deleted = file.delete();

        // 同时删除缩略图
        if (thumbnailPath != null) {
            new File(thumbnailPath).delete();
        }

        return deleted;
    }

    // ========== Comparable接口 (按时间倒序) ==========

    @Override
    public int compareTo(VideoItem other) {
        // 降序排列 (最新的在前)
        return Long.compare(other.timestamp, this.timestamp);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        VideoItem that = (VideoItem) obj;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "VideoItem{" +
                "id='" + id + '\'' +
                ", fileSize=" + getFormattedSize() +
                ", timestamp=" + getFormattedTime() +
                ", eventType='" + eventType + '\'' +
                '}';
    }
}
