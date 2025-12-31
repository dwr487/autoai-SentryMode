package com.autoai.sentrymode.core.network.models;

/**
 * 事件上报数据模型
 */
public class EventReport {
    private String event;           // 事件名称
    private String params;          // 事件参数 (JSON字符串)
    private long timestamp;         // 时间戳

    // 事件参数子模型
    public static class Params {
        private int alarmLevel;     // 告警级别: 1-低优先级 2-高优先级
        private int gSensor;        // G-sensor值
        private String picUrl;      // 图片URL
        private String picPath;     // 图片本地路径
        private String videoPath;   // 视频本地路径
        private String videoUrl;    // 视频URL

        public Params() {}

        public Params setAlarmLevel(int level) {
            this.alarmLevel = level;
            return this;
        }

        public Params setGSensor(int sensor) {
            this.gSensor = sensor;
            return this;
        }

        public Params setPicUrl(String url) {
            this.picUrl = url;
            return this;
        }

        public Params setPicPath(String path) {
            this.picPath = path;
            return this;
        }

        public Params setVideoPath(String path) {
            this.videoPath = path;
            return this;
        }

        public Params setVideoUrl(String url) {
            this.videoUrl = url;
            return this;
        }

        public int getAlarmLevel() {
            return alarmLevel;
        }

        public int getGSensor() {
            return gSensor;
        }

        public String getPicUrl() {
            return picUrl;
        }

        public String getPicPath() {
            return picPath;
        }

        public String getVideoPath() {
            return videoPath;
        }

        public String getVideoUrl() {
            return videoUrl;
        }
    }

    // 服务端响应模型
    public static class Response {
        private int code;
        private String data;
        private String msg;
        private String desc;

        public int getCode() {
            return code;
        }

        public String getData() {
            return data;
        }

        public String getMsg() {
            return msg;
        }

        public String getDesc() {
            return desc;
        }

        public boolean isSuccess() {
            return code == 200;
        }
    }

    public EventReport(String event, String params, long timestamp) {
        this.event = event;
        this.params = params;
        this.timestamp = timestamp;
    }

    public String getEvent() {
        return event;
    }

    public String getParams() {
        return params;
    }

    public long getTimestamp() {
        return timestamp;
    }
}