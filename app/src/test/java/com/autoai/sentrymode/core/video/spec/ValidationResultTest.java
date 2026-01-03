package com.autoai.sentrymode.core.video.spec;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * ValidationResult单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class ValidationResultTest {

    @Test
    public void testSuccess_ValidParameters() {
        SpecRequirement requirement = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SurfaceSpec actualSpec = new SurfaceSpec(1920, 1280, 20);

        ValidationResult result = ValidationResult.success(requirement, actualSpec);

        assertTrue(result.isValid());
        assertEquals(requirement, result.getMatchedRequirement());
        assertEquals(actualSpec, result.getActualSpec());
        assertNull(result.getErrorMessage());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testSuccess_NullRequirement_ThrowsException() {
        SurfaceSpec actualSpec = new SurfaceSpec(1920, 1280, 20);
        ValidationResult.success(null, actualSpec);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testSuccess_NullActualSpec_ThrowsException() {
        SpecRequirement requirement = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        ValidationResult.success(requirement, null);
    }

    @Test
    public void testFailed_ValidMessage() {
        ValidationResult result = ValidationResult.failed("规格不满足要求");

        assertFalse(result.isValid());
        assertNull(result.getMatchedRequirement());
        assertNull(result.getActualSpec());
        assertEquals("规格不满足要求", result.getErrorMessage());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testFailed_NullMessage_ThrowsException() {
        ValidationResult.failed(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testFailed_EmptyMessage_ThrowsException() {
        ValidationResult.failed("");
    }

    @Test
    public void testGetEncoderConfig_SuccessResult() {
        SpecRequirement requirement = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SurfaceSpec actualSpec = new SurfaceSpec(1920, 1280, 20);
        ValidationResult result = ValidationResult.success(requirement, actualSpec);

        String config = result.getEncoderConfig();

        assertTrue(config.contains("1920"));
        assertTrue(config.contains("1280"));
        assertTrue(config.contains("20"));
        assertTrue(config.contains("H.264"));
    }

    @Test
    public void testGetEncoderConfig_HigherActualSpec() {
        SpecRequirement requirement = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SurfaceSpec actualSpec = new SurfaceSpec(3840, 2560, 30);
        ValidationResult result = ValidationResult.success(requirement, actualSpec);

        String config = result.getEncoderConfig();

        // 应使用实际规格
        assertTrue(config.contains("3840"));
        assertTrue(config.contains("2560"));
        assertTrue(config.contains("30"));
        // 编码格式使用要求的格式
        assertTrue(config.contains("H.264"));
    }

    @Test(expected = IllegalStateException.class)
    public void testGetEncoderConfig_FailedResult_ThrowsException() {
        ValidationResult result = ValidationResult.failed("规格不满足");
        result.getEncoderConfig();
    }

    @Test
    public void testToString_SuccessResult() {
        SpecRequirement requirement = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SurfaceSpec actualSpec = new SurfaceSpec(1920, 1280, 20);
        ValidationResult result = ValidationResult.success(requirement, actualSpec);

        String str = result.toString();

        assertTrue(str.contains("valid=true"));
        assertTrue(str.contains("matched"));
        assertTrue(str.contains("actual"));
    }

    @Test
    public void testToString_FailedResult() {
        ValidationResult result = ValidationResult.failed("规格不满足");

        String str = result.toString();

        assertTrue(str.contains("valid=false"));
        assertTrue(str.contains("error"));
        assertTrue(str.contains("规格不满足"));
    }
}