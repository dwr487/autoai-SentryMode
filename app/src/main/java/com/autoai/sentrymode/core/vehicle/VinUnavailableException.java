package com.autoai.sentrymode.core.vehicle;

/**
 * VIN码不可用异常
 * <p>
 * 当VIN码无法获取或校验失败时抛出此异常
 * <p>
 * 异常场景:
 * 1. CarPropertyManager返回null
 * 2. VIN码为空或null
 * 3. VIN码长度不是17位
 * 4. VIN码格式不符合ISO 3779标准
 * 5. 读取VIN属性时权限不足
 * 6. Car Service未就绪
 * <p>
 * 此异常属于关键异常,应被上层捕获并处理:
 * - 禁止哨兵模式开启
 * - 上报异常到TSP
 * - 通知用户 (UI提示)
 *
 * @author ICC Team
 * @version 1.0
 */
public class VinUnavailableException extends Exception {

    /**
     * 异常类型
     */
    public enum Type {
        /** VIN码为空 */
        EMPTY("VIN码为空"),

        /** VIN码长度错误 */
        INVALID_LENGTH("VIN码长度错误"),

        /** VIN码格式错误 */
        INVALID_FORMAT("VIN码格式错误"),

        /** 读取失败 (Car Service异常) */
        READ_FAILURE("VIN码读取失败"),

        /** 权限不足 */
        PERMISSION_DENIED("权限不足"),

        /** 未知错误 */
        UNKNOWN("未知错误");

        private final String description;

        Type(String description) {
            this.description = description;
        }

        public String getDescription() {
            return description;
        }
    }

    private final Type type;

    /**
     * 构造函数 (基础)
     *
     * @param message 错误信息
     */
    public VinUnavailableException(String message) {
        super(message);
        this.type = inferType(message);
    }

    /**
     * 构造函数 (带原因)
     *
     * @param message 错误信息
     * @param cause   原始异常
     */
    public VinUnavailableException(String message, Throwable cause) {
        super(message, cause);
        this.type = inferType(message, cause);
    }

    /**
     * 构造函数 (带类型)
     *
     * @param type    异常类型
     * @param message 错误信息
     */
    public VinUnavailableException(Type type, String message) {
        super(message);
        this.type = type;
    }

    /**
     * 构造函数 (带类型和原因)
     *
     * @param type    异常类型
     * @param message 错误信息
     * @param cause   原始异常
     */
    public VinUnavailableException(Type type, String message, Throwable cause) {
        super(message, cause);
        this.type = type;
    }

    /**
     * 获取异常类型
     *
     * @return 异常类型
     */
    public Type getType() {
        return type;
    }

    /**
     * 检查是否为格式错误
     *
     * @return true=格式错误, false=其他错误
     */
    public boolean isFormatError() {
        return type == Type.INVALID_FORMAT || type == Type.INVALID_LENGTH;
    }

    /**
     * 检查是否为权限问题
     *
     * @return true=权限不足, false=其他错误
     */
    public boolean isPermissionError() {
        return type == Type.PERMISSION_DENIED;
    }

    /**
     * 获取用户友好的错误信息
     * <p>
     * 用于UI展示,避免暴露技术细节
     *
     * @return 用户友好的错误信息
     */
    public String getUserFriendlyMessage() {
        switch (type) {
            case EMPTY:
                return "车辆VIN码未配置,请联系服务中心";
            case INVALID_LENGTH:
            case INVALID_FORMAT:
                return "车辆VIN码格式异常,请联系服务中心";
            case READ_FAILURE:
                return "无法读取车辆信息,请稍后重试";
            case PERMISSION_DENIED:
                return "应用权限不足,请检查系统设置";
            case UNKNOWN:
            default:
                return "车辆信息获取失败,请联系技术支持";
        }
    }

    /**
     * 获取详细错误信息 (包含类型)
     *
     * @return 详细错误信息
     */
    public String getDetailedMessage() {
        StringBuilder sb = new StringBuilder();
        sb.append("[").append(type.getDescription()).append("] ");
        sb.append(getMessage());

        if (getCause() != null) {
            sb.append(" (原因: ").append(getCause().getMessage()).append(")");
        }

        return sb.toString();
    }

    @Override
    public String toString() {
        return "VinUnavailableException{" +
               "type=" + type +
               ", message='" + getMessage() + '\'' +
               ", cause=" + (getCause() != null ? getCause().getClass().getSimpleName() : "null") +
               '}';
    }

    // ========== 工厂方法 ==========

    /**
     * 创建"VIN码为空"异常
     *
     * @return VinUnavailableException实例
     */
    public static VinUnavailableException empty() {
        return new VinUnavailableException(Type.EMPTY, "VIN码为空");
    }

    /**
     * 创建"VIN码长度错误"异常
     *
     * @param actualLength 实际长度
     * @param expectedLength 期望长度
     * @return VinUnavailableException实例
     */
    public static VinUnavailableException invalidLength(int actualLength, int expectedLength) {
        String message = String.format("VIN码长度错误: 实际%d位, 期望%d位",
            actualLength, expectedLength);
        return new VinUnavailableException(Type.INVALID_LENGTH, message);
    }

    /**
     * 创建"VIN码格式错误"异常
     *
     * @param vin VIN码 (掩码后)
     * @return VinUnavailableException实例
     */
    public static VinUnavailableException invalidFormat(String vin) {
        String message = String.format("VIN码格式错误: %s (应为17位大写字母[A-Z除I/O/Q]和数字[0-9])",
            vin);
        return new VinUnavailableException(Type.INVALID_FORMAT, message);
    }

    /**
     * 创建"读取失败"异常
     *
     * @param cause 原始异常
     * @return VinUnavailableException实例
     */
    public static VinUnavailableException readFailure(Throwable cause) {
        String message = "VIN码读取失败: " + (cause != null ? cause.getMessage() : "未知原因");
        return new VinUnavailableException(Type.READ_FAILURE, message, cause);
    }

    /**
     * 创建"权限不足"异常
     *
     * @return VinUnavailableException实例
     */
    public static VinUnavailableException permissionDenied() {
        return new VinUnavailableException(Type.PERMISSION_DENIED,
            "权限不足: 无法访问CarPropertyManager");
    }

    // ========== 私有方法 ==========

    /**
     * 从错误信息推断异常类型
     *
     * @param message 错误信息
     * @return 异常类型
     */
    private static Type inferType(String message) {
        if (message == null) {
            return Type.UNKNOWN;
        }

        String lowerMsg = message.toLowerCase();

        if (lowerMsg.contains("为空") || lowerMsg.contains("empty") || lowerMsg.contains("null")) {
            return Type.EMPTY;
        } else if (lowerMsg.contains("长度") || lowerMsg.contains("length")) {
            return Type.INVALID_LENGTH;
        } else if (lowerMsg.contains("格式") || lowerMsg.contains("format")) {
            return Type.INVALID_FORMAT;
        } else if (lowerMsg.contains("权限") || lowerMsg.contains("permission")) {
            return Type.PERMISSION_DENIED;
        } else if (lowerMsg.contains("读取") || lowerMsg.contains("read")) {
            return Type.READ_FAILURE;
        }

        return Type.UNKNOWN;
    }

    /**
     * 从错误信息和原因推断异常类型
     *
     * @param message 错误信息
     * @param cause   原始异常
     * @return 异常类型
     */
    private static Type inferType(String message, Throwable cause) {
        // 先从message推断
        Type type = inferType(message);
        if (type != Type.UNKNOWN) {
            return type;
        }

        // 如果message没有明确类型,从cause推断
        if (cause != null) {
            String causeClass = cause.getClass().getSimpleName().toLowerCase();
            if (causeClass.contains("permission") || causeClass.contains("security")) {
                return Type.PERMISSION_DENIED;
            }
        }

        return Type.UNKNOWN;
    }
}