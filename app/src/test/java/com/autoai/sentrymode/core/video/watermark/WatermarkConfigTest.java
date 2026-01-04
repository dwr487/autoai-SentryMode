package com.autoai.sentrymode.core.video.watermark;

import android.graphics.Color;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * WatermarkConfig单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class WatermarkConfigTest {

    /**
     * 测试Builder模式
     */
    @Test
    public void testBuilder() {
        WatermarkConfig config = new WatermarkConfig.Builder()
                .showTimestamp(true)
                .timestampFormat("yyyy-MM-dd HH:mm:ss")
                .showVin(true)
                .vin("LSVNU61E8KN123456")
                .customText("Sentry Mode")
                .textSize(24)
                .textColor(Color.WHITE)
                .backgroundColor(0x80000000)
                .position(WatermarkConfig.Position.TOP_LEFT)
                .margin(16)
                .lineSpacing(8)
                .padding(12)
                .build();

        assertTrue(config.isShowTimestamp());
        assertEquals("yyyy-MM-dd HH:mm:ss", config.getTimestampFormat());
        assertTrue(config.isShowVin());
        assertEquals("LSVNU61E8KN123456", config.getVin());
        assertEquals("Sentry Mode", config.getCustomText());
        assertEquals(24, config.getTextSize());
        assertEquals(Color.WHITE, config.getTextColor());
        assertEquals(0x80000000, config.getBackgroundColor());
        assertEquals(WatermarkConfig.Position.TOP_LEFT, config.getPosition());
        assertEquals(16, config.getMargin());
        assertEquals(8, config.getLineSpacing());
        assertEquals(12, config.getPadding());
    }

    /**
     * 测试默认配置
     */
    @Test
    public void testCreateDefault() {
        String vin = "TEST123456789";
        WatermarkConfig config = WatermarkConfig.createDefault(vin);

        assertTrue(config.isShowTimestamp());
        assertTrue(config.isShowVin());
        assertEquals(vin, config.getVin());
        assertEquals(WatermarkConfig.Position.TOP_LEFT, config.getPosition());
    }

    /**
     * 测试Position枚举
     */
    @Test
    public void testPositionEnum() {
        assertEquals(0, WatermarkConfig.Position.TOP_LEFT.getValue());
        assertEquals(1, WatermarkConfig.Position.TOP_RIGHT.getValue());
        assertEquals(2, WatermarkConfig.Position.BOTTOM_LEFT.getValue());
        assertEquals(3, WatermarkConfig.Position.BOTTOM_RIGHT.getValue());
    }

    /**
     * 测试toString()
     */
    @Test
    public void testToString() {
        WatermarkConfig config = new WatermarkConfig.Builder()
                .showTimestamp(true)
                .vin("TEST123")
                .build();

        String str = config.toString();
        assertTrue(str.contains("showTimestamp=true"));
        assertTrue(str.contains("vin='TEST123'"));
    }

    /**
     * 测试只显示时间戳
     */
    @Test
    public void testTimestampOnly() {
        WatermarkConfig config = new WatermarkConfig.Builder()
                .vin("TESTVIN1234567890")  // VIN码是强制要求
                .showTimestamp(true)
                .showVin(false)
                .build();

        assertTrue(config.isShowTimestamp());
        assertFalse(config.isShowVin());
    }

    /**
     * 测试只显示VIN
     */
    @Test
    public void testVinOnly() {
        WatermarkConfig config = new WatermarkConfig.Builder()
                .showTimestamp(false)
                .showVin(true)
                .vin("VIN123")
                .build();

        assertFalse(config.isShowTimestamp());
        assertTrue(config.isShowVin());
        assertEquals("VIN123", config.getVin());
    }

    /**
     * 测试自定义文本
     */
    @Test
    public void testCustomText() {
        WatermarkConfig config = new WatermarkConfig.Builder()
                .vin("TESTVIN1234567890")  // VIN码是强制要求
                .showTimestamp(false)
                .showVin(false)
                .customText("Recording...")
                .build();

        assertEquals("Recording...", config.getCustomText());
    }

    /**
     * 测试不同位置
     */
    @Test
    public void testDifferentPositions() {
        WatermarkConfig.Position[] positions = {
                WatermarkConfig.Position.TOP_LEFT,
                WatermarkConfig.Position.TOP_RIGHT,
                WatermarkConfig.Position.BOTTOM_LEFT,
                WatermarkConfig.Position.BOTTOM_RIGHT
        };

        for (WatermarkConfig.Position pos : positions) {
            WatermarkConfig config = new WatermarkConfig.Builder()
                    .vin("TESTVIN1234567890")  // VIN码是强制要求
                    .position(pos)
                    .build();

            assertEquals(pos, config.getPosition());
        }
    }

    /**
     * 测试颜色配置
     */
    @Test
    public void testColors() {
        int textColor = 0xFFFF0000;  // 红色
        int bgColor = 0xCC000000;    // 80%透明黑色

        WatermarkConfig config = new WatermarkConfig.Builder()
                .vin("TESTVIN1234567890")  // VIN码是强制要求
                .textColor(textColor)
                .backgroundColor(bgColor)
                .build();

        assertEquals(textColor, config.getTextColor());
        assertEquals(bgColor, config.getBackgroundColor());
    }

    /**
     * 测试间距配置
     */
    @Test
    public void testSpacing() {
        WatermarkConfig config = new WatermarkConfig.Builder()
                .vin("TESTVIN1234567890")  // VIN码是强制要求
                .margin(20)
                .lineSpacing(10)
                .padding(15)
                .build();

        assertEquals(20, config.getMargin());
        assertEquals(10, config.getLineSpacing());
        assertEquals(15, config.getPadding());
    }

    /**
     * 测试时间格式
     */
    @Test
    public void testTimestampFormat() {
        String format = "HH:mm:ss";
        WatermarkConfig config = new WatermarkConfig.Builder()
                .vin("TESTVIN1234567890")  // VIN码是强制要求
                .timestampFormat(format)
                .build();

        assertEquals(format, config.getTimestampFormat());
    }
}
