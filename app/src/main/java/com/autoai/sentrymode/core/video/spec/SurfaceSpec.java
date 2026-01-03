package com.autoai.sentrymode.core.video.spec;

/**
 * Surface实际规格
 * <p>
 * 封装Surface的实际输出规格:
 * - 宽度 (像素)
 * - 高度 (像素)
 * - 帧率 (fps)
 * <p>
 * 不可变对象,线程安全
 *
 * @author ICC Team
 * @version 1.0
 */
public class SurfaceSpec {
    private final int width;
    private final int height;
    private final int fps;

    /**
     * 构造函数
     *
     * @param width  宽度 (像素)
     * @param height 高度 (像素)
     * @param fps    帧率 (fps)
     * @throws IllegalArgumentException 参数不合法时抛出
     */
    public SurfaceSpec(int width, int height, int fps) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("分辨率必须为正数: " + width + "×" + height);
        }
        if (fps <= 0) {
            throw new IllegalArgumentException("帧率必须为正数: " + fps);
        }

        this.width = width;
        this.height = height;
        this.fps = fps;
    }

    /**
     * 获取宽度
     *
     * @return 宽度 (像素)
     */
    public int getWidth() {
        return width;
    }

    /**
     * 获取高度
     *
     * @return 高度 (像素)
     */
    public int getHeight() {
        return height;
    }

    /**
     * 获取帧率
     *
     * @return 帧率 (fps)
     */
    public int getFps() {
        return fps;
    }

    /**
     * 计算总像素数
     *
     * @return 像素总数 (width × height)
     */
    public int getTotalPixels() {
        return width * height;
    }

    /**
     * 检查是否满足指定的最低要求
     *
     * @param minWidth  最低宽度
     * @param minHeight 最低高度
     * @param minFps    最低帧率
     * @return true=满足, false=不满足
     */
    public boolean meets(int minWidth, int minHeight, int minFps) {
        return this.width >= minWidth &&
               this.height >= minHeight &&
               this.fps >= minFps;
    }

    /**
     * 获取宽高比
     *
     * @return 宽高比 (width / height)
     */
    public float getAspectRatio() {
        return (float) width / height;
    }

    @Override
    public String toString() {
        return width + "×" + height + "@" + fps + "fps";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        SurfaceSpec that = (SurfaceSpec) o;

        return width == that.width &&
               height == that.height &&
               fps == that.fps;
    }

    @Override
    public int hashCode() {
        int result = width;
        result = 31 * result + height;
        result = 31 * result + fps;
        return result;
    }
}