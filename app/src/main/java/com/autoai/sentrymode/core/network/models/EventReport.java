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
        private int alarmLevel;         // 告警级别: 1-低优先级 2-高优先级
        private int gSensor;            // G-sensor值
        private String picUrl;          // 图片URL
        private String picPath;         // 图片本地路径
        private String videoPath;       // 视频本地路径
        private String videoUrl;        // 视频URL
        private String stateFrom;       // 状态转换: 从哪个状态
        private String stateTo;         // 状态转换: 到哪个状态
        private String triggerSource;   // 触发源: USER_LOCAL/USER_REMOTE/CAR_SIGNAL/ALGORITHM/SCHEDULER/SYSTEM
        private String errorReason;     // 错误原因 (用于故障事件)
        private int soc;                // 当前SOC电量
        private String riskType;        // 风险类型: APA/IMU/MANUAL
        private String riskLevel;       // 风险等级: LOW/HIGH
        private String scheduleId;      // 预约ID (用于预约触发)
        private long eventId;           // 事件ID (用于关联视频)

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

        public Params setStateFrom(String from) {
            this.stateFrom = from;
            return this;
        }

        public Params setStateTo(String to) {
            this.stateTo = to;
            return this;
        }

        public Params setTriggerSource(String source) {
            this.triggerSource = source;
            return this;
        }

        public Params setErrorReason(String reason) {
            this.errorReason = reason;
            return this;
        }

        public Params setSoc(int soc) {
            this.soc = soc;
            return this;
        }

        public Params setRiskType(String type) {
            this.riskType = type;
            return this;
        }

        public Params setRiskLevel(String level) {
            this.riskLevel = level;
            return this;
        }

        public Params setScheduleId(String id) {
            this.scheduleId = id;
            return this;
        }

        public Params setEventId(long id) {
            this.eventId = id;
            return this;
        }

        // Getters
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

        public String getStateFrom() {
            return stateFrom;
        }

        public String getStateTo() {
            return stateTo;
        }

        public String getTriggerSource() {
            return triggerSource;
        }

        public String getErrorReason() {
            return errorReason;
        }

        public int getSoc() {
            return soc;
        }

        public String getRiskType() {
            return riskType;
        }

        public String getRiskLevel() {
            return riskLevel;
        }

        public String getScheduleId() {
            return scheduleId;
        }

        public long getEventId() {
            return eventId;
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

        public void setCode(int code) {
            this.code = code;
        }

        public String getData() {
            return data;
        }

        public void setData(String data) {
            this.data = data;
        }

        public String getMsg() {
            return msg;
        }

        public void setMsg(String msg) {
            this.msg = msg;
        }

        public String getDesc() {
            return desc;
        }

        public void setDesc(String desc) {
            this.desc = desc;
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