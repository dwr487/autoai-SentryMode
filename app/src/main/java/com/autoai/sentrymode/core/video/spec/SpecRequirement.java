package com.autoai.sentrymode.core.video.spec;

/**
 * 视频规格要求
 * <p>
 * 定义一档视频规格的最低要求:
 * - 最低分辨率 (宽×高)
 * - 最低帧率
 * - 编码格式
 * - 规格描述
 * <p>
 * 不可变对象,线程安全
 *
 * @author ICC Team
 * @version 1.0
 */
public class SpecRequirement {
    private final int minWidth;
    private final int minHeight;
    private final int minFps;
    private final String codec;
    private final String description;

    /**
     * 构造函数
     *
     * @param minWidth    最低宽度 (像素)
     * @param minHeight   最低高度 (像素)
     * @param minFps      最低帧率 (fps)
     * @param codec       编码格式 ("H.264" / "H.265")
     * @param description 规格描述
     */
    public SpecRequirement(int minWidth, int minHeight, int minFps,
                          String codec, String description) {
        if (minWidth <= 0 || minHeight <= 0) {
            throw new IllegalArgumentException("分辨率必须为正数");
        }
        if (minFps <= 0) {
            throw new IllegalArgumentException("帧率必须为正数");
        }
        if (codec == null || codec.isEmpty()) {
            throw new IllegalArgumentException("编码格式不能为空");
        }

        this.minWidth = minWidth;
        this.minHeight = minHeight;
        this.minFps = minFps;
        this.codec = codec;
        this.description = description != null ? description : "未命名规格";
    }

    /**
     * 获取最低宽度
     *
     * @return 宽度 (像素)
     */
    public int getMinWidth() {
        return minWidth;
    }

    /**
     * 获取最低高度
     *
     * @return 高度 (像素)
     */
    public int getMinHeight() {
        return minHeight;
    }

    /**
     * 获取最低帧率
     *
     * @return 帧率 (fps)
     */
    public int getMinFps() {
        return minFps;
    }

    /**
     * 获取编码格式
     *
     * @return 编码格式 ("H.264" / "H.265")
     */
    public String getCodec() {
        return codec;
    }

    /**
     * 获取规格描述
     *
     * @return 描述文本
     */
    public String getDescription() {
        return description;
    }

    /**
     * 检查实际规格是否满足此要求
     *
     * @param actualWidth  实际宽度
     * @param actualHeight 实际高度
     * @param actualFps    实际帧率
     * @return true=满足, false=不满足
     */
    public boolean isSatisfiedBy(int actualWidth, int actualHeight, int actualFps) {
        return actualWidth >= minWidth &&
               actualHeight >= minHeight &&
               actualFps >= minFps;
    }

    @Override
    public String toString() {
        return String.format("%s (%dx%d@%dfps, %s)",
            description, minWidth, minHeight, minFps, codec);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        SpecRequirement that = (SpecRequirement) o;

        return minWidth == that.minWidth &&
               minHeight == that.minHeight &&
               minFps == that.minFps &&
               codec.equals(that.codec);
    }

    @Override
    public int hashCode() {
        int result = minWidth;
        result = 31 * result + minHeight;
        result = 31 * result + minFps;
        result = 31 * result + codec.hashCode();
        return result;
    }
}