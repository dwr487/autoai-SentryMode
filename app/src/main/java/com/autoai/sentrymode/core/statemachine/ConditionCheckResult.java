package com.autoai.sentrymode.core.statemachine;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 条件检查结果
 * <p>
 * 用于封装开启条件检查的结果,包括:
 * - 条件是否满足
 * - 失败原因描述
 *
 * @author ICC Team
 * @version 1.0
 */
public class ConditionCheckResult {
    private final boolean valid;
    private final String failureReason;

    private ConditionCheckResult(boolean valid, @Nullable String failureReason) {
        this.valid = valid;
        this.failureReason = failureReason;
    }

    /**
     * 创建成功结果
     */
    public static ConditionCheckResult success() {
        return new ConditionCheckResult(true, null);
    }

    /**
     * 创建失败结果
     *
     * @param reason 失败原因
     */
    public static ConditionCheckResult failed(@NonNull String reason) {
        return new ConditionCheckResult(false, reason);
    }

    /**
     * 条件是否有效
     */
    public boolean isValid() {
        return valid;
    }

    /**
     * 获取失败原因
     *
     * @return 失败原因, 如果条件有效则返回 null
     */
    @Nullable
    public String getFailureReason() {
        return failureReason;
    }

    @NonNull
    @Override
    public String toString() {
        if (valid) {
            return "ConditionCheckResult{valid=true}";
        } else {
            return "ConditionCheckResult{valid=false, reason='" + failureReason + "'}";
        }
    }
}