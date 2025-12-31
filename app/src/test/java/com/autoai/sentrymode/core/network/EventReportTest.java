package com.autoai.sentrymode.core.network;

import com.autoai.sentrymode.core.network.models.EventReport;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * EventReport 模型测试
 */
public class EventReportTest {

    @Test
    public void testParamsBuilder() {
        EventReport.Params params = new EventReport.Params()
                .setAlarmLevel(2)
                .setGSensor(100)
                .setPicUrl("https://example.com/pic.jpg")
                .setPicPath("/storage/pic.jpg")
                .setVideoUrl("https://example.com/video.mp4")
                .setVideoPath("/storage/video.mp4");

        assertEquals(2, params.getAlarmLevel());
        assertEquals(100, params.getGSensor());
        assertEquals("https://example.com/pic.jpg", params.getPicUrl());
        assertEquals("/storage/pic.jpg", params.getPicPath());
        assertEquals("https://example.com/video.mp4", params.getVideoUrl());
        assertEquals("/storage/video.mp4", params.getVideoPath());
    }

    @Test
    public void testEventReport() {
        String eventName = "test_event";
        String params = "{\"alarmLevel\":1}";
        long timestamp = System.currentTimeMillis();

        EventReport report = new EventReport(eventName, params, timestamp);

        assertEquals(eventName, report.getEvent());
        assertEquals(params, report.getParams());
        assertEquals(timestamp, report.getTimestamp());
    }

    @Test
    public void testResponse() {
        EventReport.Response response = new EventReport.Response();
        // 模拟响应数据 (实际需要通过反射或构造器设置)
        // 这里仅测试接口
        assertNotNull(response);
    }
}