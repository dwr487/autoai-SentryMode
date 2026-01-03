package com.autoai.sentrymode.core.video.spec;

/**
 * 视频规格异常
 * <p>
 * 当视频规格校验失败或提取失败时抛出此异常
 * <p>
 * 异常场景:
 * 1. Surface规格不满足最低要求
 * 2. 无法提取Surface规格 (Surface无效/损坏)
 * 3. 帧率检测超时或失败
 * <p>
 * 此异常不应被捕获后忽略,必须传递到上层进行处理:
 * - 禁止录像
 * - 上报异常到TSP
 * - 通知用户
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoSpecException extends Exception {

    /**
     * 异常类型
     */
    public enum Type {
        /** Surface规格不满足最低要求 */
        SPEC_NOT_SATISFIED("规格不满足最低要求"),

        /** 无法提取Surface规格 */
        EXTRACTION_FAILED("无法提取Surface规格"),

        /** 帧率检测失败 */
        FRAME_RATE_DETECTION_FAILED("帧率检测失败"),

        /** Surface对象无效 */
        INVALID_SURFACE("Surface对象无效");

        private final String description;

        Type(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }

    private final Type type;
    private final SurfaceSpec actualSpec;
    private final SpecRequirement requiredSpec;

    /**
     * 构造函数 (带异常类型)
     *
     * @param type    异常类型
     * @param message 错误信息
     */
    public VideoSpecException(Type type, String message) {
        super(message);
        this.type = type;
        this.actualSpec = null;
        this.requiredSpec = null;
    }

    /**
     * 构造函数 (带异常类型和原因)
     *
     * @param type    异常类型
     * @param message 错误信息
     * @param cause   原始异常
     */
    public VideoSpecException(Type type, String message, Throwable cause) {
        super(message, cause);
        this.type = type;
        this.actualSpec = null;
        this.requiredSpec = null;
    }

    /**
     * 构造函数 (规格不满足场景)
     *
     * @param message      错误信息
     * @param actualSpec   实际规格
     * @param requiredSpec 要求的规格
     */
    public VideoSpecException(String message, SurfaceSpec actualSpec, SpecRequirement requiredSpec) {
        super(message);
        this.type = Type.SPEC_NOT_SATISFIED;
        this.actualSpec = actualSpec;
        this.requiredSpec = requiredSpec;
    }

    /**
     * 获取异常类型
     *
     * @return 异常类型 (如果未指定则返回null)
     */
    public Type getType() {
        return type;
    }

    /**
     * 获取实际规格
     *
     * @return 实际规格 (如果不适用则返回null)
     */
    public SurfaceSpec getActualSpec() {
        return actualSpec;
    }

    /**
     * 获取要求的规格
     *
     * @return 要求的规格 (如果不适用则返回null)
     */
    public SpecRequirement getRequiredSpec() {
        return requiredSpec;
    }

    /**
     * 获取详细错误信息
     * <p>
     * 包含:
     * - 异常类型
     * - 实际规格 (如果有)
     * - 要求的规格 (如果有)
     * - 错误消息
     *
     * @return 详细错误信息
     */
    public String getDetailedMessage() {
        StringBuilder sb = new StringBuilder();

        if (type != null) {
            sb.append("[").append(type.getDescription()).append("] ");
        }

        sb.append(getMessage());

        if (actualSpec != null) {
            sb.append("\n实际规格: ").append(actualSpec);
        }

        if (requiredSpec != null) {
            sb.append("\n最低要求: ").append(requiredSpec);
        }

        return sb.toString();
    }

    @Override
    public String toString() {
        return "VideoSpecException{" +
               "type=" + (type != null ? type.getDescription() : "未知") +
               ", message='" + getMessage() + '\'' +
               ", actualSpec=" + actualSpec +
               ", requiredSpec=" + requiredSpec +
               '}';
    }

    /**
     * 工厂方法: 创建规格不满足异常
     *
     * @param actualSpec   实际规格
     * @param requiredSpec 最低要求
     * @return VideoSpecException实例
     */
    public static VideoSpecException specNotSatisfied(SurfaceSpec actualSpec, SpecRequirement requiredSpec) {
        String message = String.format(
            "视频规格不满足最低要求: 实际=%s, 要求=%s",
            actualSpec,
            requiredSpec
        );
        return new VideoSpecException(message, actualSpec, requiredSpec);
    }

    /**
     * 工厂方法: 创建提取失败异常
     *
     * @param cause 原始异常
     * @return VideoSpecException实例
     */
    public static VideoSpecException extractionFailed(Throwable cause) {
        return new VideoSpecException(
            Type.EXTRACTION_FAILED,
            "无法提取Surface规格: " + cause.getMessage(),
            cause
        );
    }

    /**
     * 工厂方法: 创建帧率检测失败异常
     *
     * @param message 错误信息
     * @return VideoSpecException实例
     */
    public static VideoSpecException frameRateDetectionFailed(String message) {
        return new VideoSpecException(Type.FRAME_RATE_DETECTION_FAILED, message);
    }

    /**
     * 工厂方法: 创建无效Surface异常
     *
     * @return VideoSpecException实例
     */
    public static VideoSpecException invalidSurface() {
        return new VideoSpecException(Type.INVALID_SURFACE, "Surface对象无效或为null");
    }
}