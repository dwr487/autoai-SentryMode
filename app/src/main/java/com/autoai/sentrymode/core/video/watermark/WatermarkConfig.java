package com.autoai.sentrymode.core.video.watermark;

import android.graphics.Color;

/**
 * 水印配置
 * <p>
 * 配置视频水印的内容、样式和位置
 * <p>
 * 水印内容:
 * - 时间戳 (格式: yyyy-MM-dd HH:mm:ss)
 * - VIN码 (车辆识别号)
 * - 自定义文本
 * <p>
 * 水印样式:
 * - 字体大小
 * - 文字颜色
 * - 背景颜色 (半透明)
 * - 位置 (左上/右上/左下/右下)
 *
 * @author ICC Team
 * @version 1.0
 */
public class WatermarkConfig {
    private static final String TAG = "WatermarkConfig";

    /**
     * 水印位置枚举
     */
    public enum Position {
        TOP_LEFT(0),      // 左上角
        TOP_RIGHT(1),     // 右上角
        BOTTOM_LEFT(2),   // 左下角
        BOTTOM_RIGHT(3);  // 右下角

        private final int value;

        Position(int value) {
            this.value = value;
        }

        public int getValue() {
            return value;
        }
    }

    // ========== 水印内容 ==========

    /**
     * 是否显示时间戳
     */
    private boolean showTimestamp = true;

    /**
     * 时间戳格式
     */
    private String timestampFormat = "yyyy-MM-dd HH:mm:ss";

    /**
     * 是否显示VIN码
     */
    private boolean showVin = true;

    /**
     * VIN码 (车辆识别号)
     */
    private String vin = "";

    /**
     * 自定义文本
     */
    private String customText = "";

    // ========== 水印样式 ==========

    /**
     * 字体大小 (像素)
     */
    private int textSize = 24;

    /**
     * 文字颜色 (ARGB)
     */
    private int textColor = Color.WHITE;

    /**
     * 背景颜色 (ARGB, 半透明)
     */
    private int backgroundColor = 0x80000000; // 50%透明黑色

    /**
     * 水印位置
     */
    private Position position = Position.TOP_LEFT;

    /**
     * 边距 (像素)
     */
    private int margin = 16;

    /**
     * 行间距 (像素)
     */
    private int lineSpacing = 8;

    /**
     * 内边距 (像素)
     */
    private int padding = 12;

    // ========== Builder模式 ==========

    private WatermarkConfig() {
    }

    public static class Builder {
        private final WatermarkConfig config;

        public Builder() {
            config = new WatermarkConfig();
        }

        /**
         * 设置是否显示时间戳
         */
        public Builder showTimestamp(boolean show) {
            config.showTimestamp = show;
            return this;
        }

        /**
         * 设置时间戳格式
         */
        public Builder timestampFormat(String format) {
            config.timestampFormat = format;
            return this;
        }

        /**
         * 设置是否显示VIN码
         */
        public Builder showVin(boolean show) {
            config.showVin = show;
            return this;
        }

        /**
         * 设置VIN码 (强制要求)
         * <p>
         * VIN码为哨兵模式强制要求项,不能为空
         *
         * @param vin VIN码 (17位标准格式)
         * @return Builder实例
         * @throws IllegalArgumentException VIN码为null或空
         */
        public Builder vin(String vin) {
            if (vin == null || vin.trim().isEmpty()) {
                throw new IllegalArgumentException("VIN码不能为空");
            }
            config.vin = vin.trim();
            return this;
        }

        /**
         * 设置自定义文本
         */
        public Builder customText(String text) {
            config.customText = text;
            return this;
        }

        /**
         * 设置字体大小
         */
        public Builder textSize(int size) {
            config.textSize = size;
            return this;
        }

        /**
         * 设置文字颜色
         */
        public Builder textColor(int color) {
            config.textColor = color;
            return this;
        }

        /**
         * 设置背景颜色
         */
        public Builder backgroundColor(int color) {
            config.backgroundColor = color;
            return this;
        }

        /**
         * 设置水印位置
         */
        public Builder position(Position position) {
            config.position = position;
            return this;
        }

        /**
         * 设置边距
         */
        public Builder margin(int margin) {
            config.margin = margin;
            return this;
        }

        /**
         * 设置行间距
         */
        public Builder lineSpacing(int spacing) {
            config.lineSpacing = spacing;
            return this;
        }

        /**
         * 设置内边距
         */
        public Builder padding(int padding) {
            config.padding = padding;
            return this;
        }

        /**
         * 构建配置
         * <p>
         * 强制校验:
         * - VIN码必须已设置且非空 (哨兵模式合规性要求)
         *
         * @return WatermarkConfig实例
         * @throws IllegalStateException VIN码未设置或为空
         */
        public WatermarkConfig build() {
            // 强制检查VIN码 (合规性要求)
            if (config.vin == null || config.vin.trim().isEmpty()) {
                throw new IllegalStateException(
                    "必须设置VIN码 (哨兵模式合规性要求,请使用vin()方法设置)"
                );
            }

            return config;
        }
    }

    // ========== Getters ==========

    public boolean isShowTimestamp() {
        return showTimestamp;
    }

    public String getTimestampFormat() {
        return timestampFormat;
    }

    public boolean isShowVin() {
        return showVin;
    }

    public String getVin() {
        return vin;
    }

    public String getCustomText() {
        return customText;
    }

    public int getTextSize() {
        return textSize;
    }

    public int getTextColor() {
        return textColor;
    }

    public int getBackgroundColor() {
        return backgroundColor;
    }

    public Position getPosition() {
        return position;
    }

    public int getMargin() {
        return margin;
    }

    public int getLineSpacing() {
        return lineSpacing;
    }

    public int getPadding() {
        return padding;
    }

    /**
     * 创建默认配置
     */
    public static WatermarkConfig createDefault(String vin) {
        return new Builder()
                .showTimestamp(true)
                .showVin(true)
                .vin(vin)
                .position(Position.TOP_LEFT)
                .build();
    }

    @Override
    public String toString() {
        return "WatermarkConfig{" +
                "showTimestamp=" + showTimestamp +
                ", showVin=" + showVin +
                ", vin='" + vin + '\'' +
                ", position=" + position +
                ", textSize=" + textSize +
                '}';
    }
}
