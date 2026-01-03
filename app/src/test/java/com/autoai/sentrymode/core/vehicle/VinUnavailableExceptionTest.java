package com.autoai.sentrymode.core.vehicle;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * VinUnavailableException单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class VinUnavailableExceptionTest {

    @Test
    public void testConstructor_WithMessage() {
        VinUnavailableException ex = new VinUnavailableException("测试错误");

        assertEquals("测试错误", ex.getMessage());
        assertNotNull(ex.getType());
    }

    @Test
    public void testConstructor_WithMessageAndCause() {
        Throwable cause = new RuntimeException("原始异常");
        VinUnavailableException ex = new VinUnavailableException("测试错误", cause);

        assertEquals("测试错误", ex.getMessage());
        assertEquals(cause, ex.getCause());
        assertNotNull(ex.getType());
    }

    @Test
    public void testConstructor_WithType() {
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.EMPTY,
            "VIN码为空"
        );

        assertEquals(VinUnavailableException.Type.EMPTY, ex.getType());
        assertEquals("VIN码为空", ex.getMessage());
    }

    @Test
    public void testConstructor_WithTypeAndCause() {
        Throwable cause = new SecurityException("权限不足");
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.PERMISSION_DENIED,
            "权限不足",
            cause
        );

        assertEquals(VinUnavailableException.Type.PERMISSION_DENIED, ex.getType());
        assertEquals("权限不足", ex.getMessage());
        assertEquals(cause, ex.getCause());
    }

    // ========== 类型推断测试 ==========

    @Test
    public void testTypeInference_Empty() {
        VinUnavailableException ex = new VinUnavailableException("VIN码为空");
        assertEquals(VinUnavailableException.Type.EMPTY, ex.getType());
    }

    @Test
    public void testTypeInference_EmptyEnglish() {
        VinUnavailableException ex = new VinUnavailableException("VIN is empty");
        assertEquals(VinUnavailableException.Type.EMPTY, ex.getType());
    }

    @Test
    public void testTypeInference_InvalidLength() {
        VinUnavailableException ex = new VinUnavailableException("VIN码长度错误");
        assertEquals(VinUnavailableException.Type.INVALID_LENGTH, ex.getType());
    }

    @Test
    public void testTypeInference_InvalidFormat() {
        VinUnavailableException ex = new VinUnavailableException("VIN码格式错误");
        assertEquals(VinUnavailableException.Type.INVALID_FORMAT, ex.getType());
    }

    @Test
    public void testTypeInference_Permission() {
        VinUnavailableException ex = new VinUnavailableException("权限不足");
        assertEquals(VinUnavailableException.Type.PERMISSION_DENIED, ex.getType());
    }

    @Test
    public void testTypeInference_ReadFailure() {
        VinUnavailableException ex = new VinUnavailableException("VIN码读取失败");
        assertEquals(VinUnavailableException.Type.READ_FAILURE, ex.getType());
    }

    @Test
    public void testTypeInference_Unknown() {
        VinUnavailableException ex = new VinUnavailableException("未知错误");
        assertEquals(VinUnavailableException.Type.UNKNOWN, ex.getType());
    }

    @Test
    public void testTypeInference_FromCause() {
        SecurityException cause = new SecurityException("权限拒绝");
        VinUnavailableException ex = new VinUnavailableException("发生错误", cause);
        assertEquals(VinUnavailableException.Type.PERMISSION_DENIED, ex.getType());
    }

    // ========== 类型检查方法测试 ==========

    @Test
    public void testIsFormatError_True() {
        VinUnavailableException ex1 = new VinUnavailableException(
            VinUnavailableException.Type.INVALID_FORMAT,
            "格式错误"
        );
        VinUnavailableException ex2 = new VinUnavailableException(
            VinUnavailableException.Type.INVALID_LENGTH,
            "长度错误"
        );

        assertTrue(ex1.isFormatError());
        assertTrue(ex2.isFormatError());
    }

    @Test
    public void testIsFormatError_False() {
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.READ_FAILURE,
            "读取失败"
        );

        assertFalse(ex.isFormatError());
    }

    @Test
    public void testIsPermissionError_True() {
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.PERMISSION_DENIED,
            "权限不足"
        );

        assertTrue(ex.isPermissionError());
    }

    @Test
    public void testIsPermissionError_False() {
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.EMPTY,
            "VIN码为空"
        );

        assertFalse(ex.isPermissionError());
    }

    // ========== 用户友好消息测试 ==========

    @Test
    public void testGetUserFriendlyMessage_Empty() {
        VinUnavailableException ex = VinUnavailableException.empty();
        assertTrue(ex.getUserFriendlyMessage().contains("VIN码未配置"));
    }

    @Test
    public void testGetUserFriendlyMessage_InvalidLength() {
        VinUnavailableException ex = VinUnavailableException.invalidLength(16, 17);
        assertTrue(ex.getUserFriendlyMessage().contains("格式异常"));
    }

    @Test
    public void testGetUserFriendlyMessage_InvalidFormat() {
        VinUnavailableException ex = VinUnavailableException.invalidFormat("INVALID");
        assertTrue(ex.getUserFriendlyMessage().contains("格式异常"));
    }

    @Test
    public void testGetUserFriendlyMessage_ReadFailure() {
        VinUnavailableException ex = VinUnavailableException.readFailure(new RuntimeException());
        assertTrue(ex.getUserFriendlyMessage().contains("无法读取"));
    }

    @Test
    public void testGetUserFriendlyMessage_PermissionDenied() {
        VinUnavailableException ex = VinUnavailableException.permissionDenied();
        assertTrue(ex.getUserFriendlyMessage().contains("权限"));
    }

    // ========== 详细消息测试 ==========

    @Test
    public void testGetDetailedMessage_WithType() {
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.EMPTY,
            "VIN码为空"
        );

        String detailed = ex.getDetailedMessage();
        assertTrue(detailed.contains("VIN码为空"));
        assertTrue(detailed.contains("["));
    }

    @Test
    public void testGetDetailedMessage_WithCause() {
        RuntimeException cause = new RuntimeException("原始错误");
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.READ_FAILURE,
            "读取失败",
            cause
        );

        String detailed = ex.getDetailedMessage();
        assertTrue(detailed.contains("读取失败"));
        assertTrue(detailed.contains("原始错误"));
    }

    // ========== 工厂方法测试 ==========

    @Test
    public void testFactoryMethod_Empty() {
        VinUnavailableException ex = VinUnavailableException.empty();

        assertEquals(VinUnavailableException.Type.EMPTY, ex.getType());
        assertTrue(ex.getMessage().contains("空"));
    }

    @Test
    public void testFactoryMethod_InvalidLength() {
        VinUnavailableException ex = VinUnavailableException.invalidLength(16, 17);

        assertEquals(VinUnavailableException.Type.INVALID_LENGTH, ex.getType());
        assertTrue(ex.getMessage().contains("16"));
        assertTrue(ex.getMessage().contains("17"));
    }

    @Test
    public void testFactoryMethod_InvalidFormat() {
        VinUnavailableException ex = VinUnavailableException.invalidFormat("INVALID_VIN");

        assertEquals(VinUnavailableException.Type.INVALID_FORMAT, ex.getType());
        assertTrue(ex.getMessage().contains("INVALID_VIN"));
    }

    @Test
    public void testFactoryMethod_ReadFailure() {
        RuntimeException cause = new RuntimeException("底层异常");
        VinUnavailableException ex = VinUnavailableException.readFailure(cause);

        assertEquals(VinUnavailableException.Type.READ_FAILURE, ex.getType());
        assertEquals(cause, ex.getCause());
        assertTrue(ex.getMessage().contains("底层异常"));
    }

    @Test
    public void testFactoryMethod_ReadFailure_NullCause() {
        VinUnavailableException ex = VinUnavailableException.readFailure(null);

        assertEquals(VinUnavailableException.Type.READ_FAILURE, ex.getType());
        assertTrue(ex.getMessage().contains("未知原因"));
    }

    @Test
    public void testFactoryMethod_PermissionDenied() {
        VinUnavailableException ex = VinUnavailableException.permissionDenied();

        assertEquals(VinUnavailableException.Type.PERMISSION_DENIED, ex.getType());
        assertTrue(ex.getMessage().contains("权限"));
    }

    // ========== toString测试 ==========

    @Test
    public void testToString() {
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.INVALID_FORMAT,
            "格式错误"
        );

        String str = ex.toString();
        assertTrue(str.contains("VinUnavailableException"));
        assertTrue(str.contains("INVALID_FORMAT"));
        assertTrue(str.contains("格式错误"));
    }

    @Test
    public void testToString_WithCause() {
        RuntimeException cause = new RuntimeException();
        VinUnavailableException ex = new VinUnavailableException(
            VinUnavailableException.Type.READ_FAILURE,
            "读取失败",
            cause
        );

        String str = ex.toString();
        assertTrue(str.contains("RuntimeException"));
    }

    // ========== Type枚举测试 ==========

    @Test
    public void testType_GetDescription() {
        assertEquals("VIN码为空",
            VinUnavailableException.Type.EMPTY.getDescription());
        assertEquals("VIN码长度错误",
            VinUnavailableException.Type.INVALID_LENGTH.getDescription());
        assertEquals("VIN码格式错误",
            VinUnavailableException.Type.INVALID_FORMAT.getDescription());
        assertEquals("VIN码读取失败",
            VinUnavailableException.Type.READ_FAILURE.getDescription());
        assertEquals("权限不足",
            VinUnavailableException.Type.PERMISSION_DENIED.getDescription());
        assertEquals("未知错误",
            VinUnavailableException.Type.UNKNOWN.getDescription());
    }
}
