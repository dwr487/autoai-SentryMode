package com.autoai.sentrymode.core.storage;

import android.os.Environment;
import android.os.StatFs;

import com.autoai.sentrymode.utils.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 存储管理器 - 配额管理与文件回收
 * <p>
 * 存储配额:
 * - 高风险视频 (APH): 40%
 * - 低风险视频 (APL): 30%
 * - 普通录像: 30%
 * <p>
 * 回收策略:
 * - LRU (最近最少使用)
 * - 风险优先 (优先保留高风险视频)
 * - 按时间老化回收
 *
 * @author ICC Team
 * @version 1.0
 */
public class StorageManager {
    private static final String TAG = "StorageManager";

    // 存储路径
    private static final String ROOT_PATH = Environment.getExternalStorageDirectory() + "/SentryMode";

    // 配额比例
    private static final float QUOTA_HIGH_RISK = 0.40f;  // 40% 高风险
    private static final float QUOTA_LOW_RISK = 0.30f;   // 30% 低风险
    private static final float QUOTA_NORMAL = 0.30f;     // 30% 普通

    // 最小剩余空间 (100MB)
    private static final long MIN_FREE_SPACE = 100 * 1024 * 1024;

    // 文件类型
    public enum FileType {
        HIGH_RISK("APH", QUOTA_HIGH_RISK),
        LOW_RISK("APL", QUOTA_LOW_RISK),
        NORMAL("NORMAL", QUOTA_NORMAL);

        private final String prefix;
        private final float quota;

        FileType(String prefix, float quota) {
            this.prefix = prefix;
            this.quota = quota;
        }

        public String getPrefix() {
            return prefix;
        }

        public float getQuota() {
            return quota;
        }
    }

    private final File rootDir;

    /**
     * 构造函数
     */
    public StorageManager() {
        this.rootDir = new File(ROOT_PATH);

        // 创建根目录
        if (!rootDir.exists()) {
            rootDir.mkdirs();
        }

        Logger.i(TAG, "StorageManager initialized: " + ROOT_PATH);
    }

    /**
     * 检查存储空间是否足够
     *
     * @param fileType 文件类型
     * @param estimatedSize 预估文件大小 (字节)
     * @return true=空间足够, false=空间不足
     */
    public boolean checkSpace(FileType fileType, long estimatedSize) {
        // 1. 检查总剩余空间
        long freeSpace = getFreeSpace();
        if (freeSpace < MIN_FREE_SPACE + estimatedSize) {
            Logger.w(TAG, "Free space insufficient: " + (freeSpace / 1024 / 1024) + " MB");
            return false;
        }

        // 2. 检查配额
        long totalSpace = getTotalSpace();
        long quotaSpace = (long) (totalSpace * fileType.getQuota());
        long usedSpace = getUsedSpace(fileType);

        if (usedSpace + estimatedSize > quotaSpace) {
            Logger.w(TAG, fileType + " quota exceeded: " +
                    (usedSpace / 1024 / 1024) + " MB / " +
                    (quotaSpace / 1024 / 1024) + " MB");

            // 尝试回收旧文件
            return reclaimSpace(fileType, estimatedSize);
        }

        return true;
    }

    /**
     * 回收空间
     *
     * @param fileType 文件类型
     * @param needed 需要的空间 (字节)
     * @return true=回收成功, false=回收失败
     */
    public boolean reclaimSpace(FileType fileType, long needed) {
        Logger.i(TAG, "Reclaim space for " + fileType + ": " + (needed / 1024 / 1024) + " MB");

        // 获取该类型的所有文件
        List<VideoFile> files = getVideoFiles(fileType);
        if (files.isEmpty()) {
            Logger.w(TAG, "No files to reclaim");
            return false;
        }

        // 按时间排序 (LRU: 最旧的文件优先删除)
        Collections.sort(files, Comparator.comparingLong(VideoFile::getLastModified));

        long reclaimed = 0;
        for (VideoFile file : files) {
            if (reclaimed >= needed) {
                break;
            }

            // 删除文件
            if (deleteVideoFile(file)) {
                reclaimed += file.getSize();
                Logger.i(TAG, "Deleted: " + file.getName() + " (" +
                        (file.getSize() / 1024 / 1024) + " MB)");
            }
        }

        Logger.i(TAG, "Reclaimed " + (reclaimed / 1024 / 1024) + " MB");
        return reclaimed >= needed;
    }

    /**
     * 全局空间回收 (按风险优先级)
     * <p>
     * 优先保留高风险视频,回收顺序:
     * 1. 普通录像 (最低优先级)
     * 2. 低风险视频
     * 3. 高风险视频 (最高优先级)
     *
     * @param needed 需要的空间 (字节)
     * @return true=回收成功, false=回收失败
     */
    public boolean globalReclaim(long needed) {
        Logger.i(TAG, "Global reclaim: " + (needed / 1024 / 1024) + " MB");

        long reclaimed = 0;

        // 1. 优先回收普通录像
        if (reclaimed < needed) {
            List<VideoFile> normalFiles = getVideoFiles(FileType.NORMAL);
            reclaimed += reclaimFromList(normalFiles, needed - reclaimed);
        }

        // 2. 回收低风险视频
        if (reclaimed < needed) {
            List<VideoFile> lowRiskFiles = getVideoFiles(FileType.LOW_RISK);
            reclaimed += reclaimFromList(lowRiskFiles, needed - reclaimed);
        }

        // 3. 最后回收高风险视频
        if (reclaimed < needed) {
            List<VideoFile> highRiskFiles = getVideoFiles(FileType.HIGH_RISK);
            reclaimed += reclaimFromList(highRiskFiles, needed - reclaimed);
        }

        Logger.i(TAG, "Global reclaimed " + (reclaimed / 1024 / 1024) + " MB");
        return reclaimed >= needed;
    }

    /**
     * 获取剩余空间
     *
     * @return 字节数
     */
    public long getFreeSpace() {
        StatFs stat = new StatFs(rootDir.getPath());
        return stat.getAvailableBytes();
    }

    /**
     * 获取总空间
     *
     * @return 字节数
     */
    public long getTotalSpace() {
        StatFs stat = new StatFs(rootDir.getPath());
        return stat.getTotalBytes();
    }

    /**
     * 获取已用空间 (指定类型)
     *
     * @param fileType 文件类型
     * @return 字节数
     */
    public long getUsedSpace(FileType fileType) {
        List<VideoFile> files = getVideoFiles(fileType);
        long total = 0;
        for (VideoFile file : files) {
            total += file.getSize();
        }
        return total;
    }

    /**
     * 获取存储统计信息
     *
     * @return 统计字符串
     */
    public String getStats() {
        long total = getTotalSpace();
        long free = getFreeSpace();
        long used = total - free;

        long highRiskUsed = getUsedSpace(FileType.HIGH_RISK);
        long lowRiskUsed = getUsedSpace(FileType.LOW_RISK);
        long normalUsed = getUsedSpace(FileType.NORMAL);

        return String.format(
                "Storage: %.2f GB / %.2f GB (%.1f%% used)\n" +
                        "  High Risk: %.2f GB (%.1f%%)\n" +
                        "  Low Risk: %.2f GB (%.1f%%)\n" +
                        "  Normal: %.2f GB (%.1f%%)",
                used / (1024.0 * 1024 * 1024),
                total / (1024.0 * 1024 * 1024),
                (used * 100.0 / total),
                highRiskUsed / (1024.0 * 1024 * 1024),
                (highRiskUsed * 100.0 / total),
                lowRiskUsed / (1024.0 * 1024 * 1024),
                (lowRiskUsed * 100.0 / total),
                normalUsed / (1024.0 * 1024 * 1024),
                (normalUsed * 100.0 / total)
        );
    }

    // ========== 内部方法 ==========

    /**
     * 获取视频文件列表
     *
     * @param fileType 文件类型
     * @return 文件列表
     */
    private List<VideoFile> getVideoFiles(FileType fileType) {
        List<VideoFile> result = new ArrayList<>();

        File[] dirs = rootDir.listFiles();
        if (dirs == null) {
            return result;
        }

        // 遍历所有子目录
        for (File dir : dirs) {
            if (!dir.isDirectory()) {
                continue;
            }

            File[] files = dir.listFiles();
            if (files == null) {
                continue;
            }

            // 查找匹配类型的视频文件
            for (File file : files) {
                if (file.isFile() && file.getName().endsWith(".mp4")) {
                    if (file.getName().startsWith(fileType.getPrefix())) {
                        result.add(new VideoFile(file, fileType));
                    }
                }
            }
        }

        return result;
    }

    /**
     * 从列表中回收空间
     *
     * @param files 文件列表
     * @param needed 需要的空间
     * @return 实际回收的空间
     */
    private long reclaimFromList(List<VideoFile> files, long needed) {
        // 按时间排序 (LRU)
        Collections.sort(files, Comparator.comparingLong(VideoFile::getLastModified));

        long reclaimed = 0;
        for (VideoFile file : files) {
            if (reclaimed >= needed) {
                break;
            }

            if (deleteVideoFile(file)) {
                reclaimed += file.getSize();
            }
        }

        return reclaimed;
    }

    /**
     * 删除视频文件及其目录 (如果目录为空)
     *
     * @param videoFile 视频文件
     * @return true=删除成功, false=删除失败
     */
    private boolean deleteVideoFile(VideoFile videoFile) {
        File file = videoFile.getFile();

        // 删除文件
        if (!file.delete()) {
            Logger.e(TAG, "Failed to delete: " + file.getName());
            return false;
        }

        // 尝试删除父目录 (如果为空)
        File parent = file.getParentFile();
        if (parent != null) {
            File[] siblings = parent.listFiles();
            if (siblings == null || siblings.length == 0) {
                parent.delete();
            }
        }

        return true;
    }

    /**
     * 视频文件信息
     */
    private static class VideoFile {
        private final File file;
        private final FileType fileType;

        public VideoFile(File file, FileType fileType) {
            this.file = file;
            this.fileType = fileType;
        }

        public File getFile() {
            return file;
        }

        public String getName() {
            return file.getName();
        }

        public long getSize() {
            return file.length();
        }

        public long getLastModified() {
            return file.lastModified();
        }

        public FileType getFileType() {
            return fileType;
        }
    }
}