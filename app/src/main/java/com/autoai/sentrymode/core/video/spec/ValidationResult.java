package com.autoai.sentrymode.core.video.spec;

/**
 * 视频规格校验结果
 * <p>
 * 封装校验结果的不可变对象:
 * - 是否通过
 * - 匹配的规格要求
 * - 实际规格
 * - 错误信息
 * <p>
 * 使用工厂方法创建:
 * - ValidationResult.success(...) - 校验通过
 * - ValidationResult.failed(...) - 校验失败
 *
 * @author ICC Team
 * @version 1.0
 */
public class ValidationResult {
    private final boolean valid;
    private final SpecRequirement matchedRequirement;
    private final SurfaceSpec actualSpec;
    private final String errorMessage;

    /**
     * 私有构造函数 (通过工厂方法创建)
     */
    private ValidationResult(boolean valid, SpecRequirement matchedRequirement,
                           SurfaceSpec actualSpec, String errorMessage) {
        this.valid = valid;
        this.matchedRequirement = matchedRequirement;
        this.actualSpec = actualSpec;
        this.errorMessage = errorMessage;
    }

    /**
     * 创建成功结果
     *
     * @param requirement 匹配的规格要求
     * @param actualSpec  实际规格
     * @return 成功结果
     */
    public static ValidationResult success(SpecRequirement requirement, SurfaceSpec actualSpec) {
        if (requirement == null || actualSpec == null) {
            throw new IllegalArgumentException("requirement和actualSpec不能为null");
        }
        return new ValidationResult(true, requirement, actualSpec, null);
    }

    /**
     * 创建失败结果
     *
     * @param errorMessage 错误信息
     * @return 失败结果
     */
    public static ValidationResult failed(String errorMessage) {
        if (errorMessage == null || errorMessage.isEmpty()) {
            throw new IllegalArgumentException("errorMessage不能为空");
        }
        return new ValidationResult(false, null, null, errorMessage);
    }

    /**
     * 检查是否校验通过
     *
     * @return true=通过, false=失败
     */
    public boolean isValid() {
        return valid;
    }

    /**
     * 获取匹配的规格要求
     *
     * @return 规格要求 (失败时返回null)
     */
    public SpecRequirement getMatchedRequirement() {
        return matchedRequirement;
    }

    /**
     * 获取实际规格
     *
     * @return 实际规格 (失败时返回null)
     */
    public SurfaceSpec getActualSpec() {
        return actualSpec;
    }

    /**
     * 获取错误信息
     *
     * @return 错误信息 (成功时返回null)
     */
    public String getErrorMessage() {
        return errorMessage;
    }

    /**
     * 获取建议的编码器配置
     * <p>
     * 根据匹配的规格要求,返回建议的编码器参数:
     * - 分辨率: 使用实际规格
     * - 帧率: 使用实际规格
     * - 编码格式: 使用要求的编码格式
     *
     * @return 编码器配置描述
     * @throws IllegalStateException 校验失败时调用
     */
    public String getEncoderConfig() {
        if (!valid) {
            throw new IllegalStateException("校验失败,无法获取编码器配置");
        }

        return String.format(
            "分辨率: %dx%d, 帧率: %dfps, 编码: %s",
            actualSpec.getWidth(),
            actualSpec.getHeight(),
            actualSpec.getFps(),
            matchedRequirement.getCodec()
        );
    }

    @Override
    public String toString() {
        if (valid) {
            return "ValidationResult{" +
                   "valid=true, " +
                   "matched=" + matchedRequirement + ", " +
                   "actual=" + actualSpec +
                   "}";
        } else {
            return "ValidationResult{" +
                   "valid=false, " +
                   "error='" + errorMessage + '\'' +
                   "}";
        }
    }
}