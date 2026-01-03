package com.autoai.sentrymode.core.video.spec;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * VideoSpecException单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoSpecExceptionTest {

    @Test
    public void testConstructor_WithType() {
        VideoSpecException ex = new VideoSpecException(
            VideoSpecException.Type.INVALID_SURFACE,
            "Surface无效"
        );

        assertEquals(VideoSpecException.Type.INVALID_SURFACE, ex.getType());
        assertEquals("Surface无效", ex.getMessage());
        assertNull(ex.getActualSpec());
        assertNull(ex.getRequiredSpec());
    }

    @Test
    public void testConstructor_WithTypeAndCause() {
        Throwable cause = new RuntimeException("原始异常");
        VideoSpecException ex = new VideoSpecException(
            VideoSpecException.Type.EXTRACTION_FAILED,
            "提取失败",
            cause
        );

        assertEquals(VideoSpecException.Type.EXTRACTION_FAILED, ex.getType());
        assertEquals("提取失败", ex.getMessage());
        assertEquals(cause, ex.getCause());
    }

    @Test
    public void testConstructor_SpecNotSatisfied() {
        SurfaceSpec actualSpec = new SurfaceSpec(1280, 960, 15);
        SpecRequirement requiredSpec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        VideoSpecException ex = new VideoSpecException(
            "规格不满足",
            actualSpec,
            requiredSpec
        );

        assertEquals(VideoSpecException.Type.SPEC_NOT_SATISFIED, ex.getType());
        assertEquals("规格不满足", ex.getMessage());
        assertEquals(actualSpec, ex.getActualSpec());
        assertEquals(requiredSpec, ex.getRequiredSpec());
    }

    @Test
    public void testFactoryMethod_SpecNotSatisfied() {
        SurfaceSpec actualSpec = new SurfaceSpec(1280, 960, 15);
        SpecRequirement requiredSpec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        VideoSpecException ex = VideoSpecException.specNotSatisfied(actualSpec, requiredSpec);

        assertEquals(VideoSpecException.Type.SPEC_NOT_SATISFIED, ex.getType());
        assertTrue(ex.getMessage().contains("规格不满足"));
        assertTrue(ex.getMessage().contains("1280×960@15fps"));
        assertEquals(actualSpec, ex.getActualSpec());
        assertEquals(requiredSpec, ex.getRequiredSpec());
    }

    @Test
    public void testFactoryMethod_ExtractionFailed() {
        Throwable cause = new RuntimeException("Canvas锁定失败");
        VideoSpecException ex = VideoSpecException.extractionFailed(cause);

        assertEquals(VideoSpecException.Type.EXTRACTION_FAILED, ex.getType());
        assertTrue(ex.getMessage().contains("无法提取Surface规格"));
        assertTrue(ex.getMessage().contains("Canvas锁定失败"));
        assertEquals(cause, ex.getCause());
    }

    @Test
    public void testFactoryMethod_FrameRateDetectionFailed() {
        VideoSpecException ex = VideoSpecException.frameRateDetectionFailed("检测超时");

        assertEquals(VideoSpecException.Type.FRAME_RATE_DETECTION_FAILED, ex.getType());
        assertEquals("检测超时", ex.getMessage());
    }

    @Test
    public void testFactoryMethod_InvalidSurface() {
        VideoSpecException ex = VideoSpecException.invalidSurface();

        assertEquals(VideoSpecException.Type.INVALID_SURFACE, ex.getType());
        assertTrue(ex.getMessage().contains("Surface对象无效"));
    }

    @Test
    public void testGetDetailedMessage_WithAllInfo() {
        SurfaceSpec actualSpec = new SurfaceSpec(1280, 960, 15);
        SpecRequirement requiredSpec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        VideoSpecException ex = new VideoSpecException(
            "规格不满足",
            actualSpec,
            requiredSpec
        );

        String detailed = ex.getDetailedMessage();

        assertTrue(detailed.contains("规格不满足最低要求"));
        assertTrue(detailed.contains("规格不满足"));
        assertTrue(detailed.contains("实际规格"));
        assertTrue(detailed.contains("1280×960@15fps"));
        assertTrue(detailed.contains("最低要求"));
    }

    @Test
    public void testGetDetailedMessage_WithoutSpecs() {
        VideoSpecException ex = new VideoSpecException(
            VideoSpecException.Type.INVALID_SURFACE,
            "Surface无效"
        );

        String detailed = ex.getDetailedMessage();

        assertTrue(detailed.contains("Surface对象无效"));
        assertTrue(detailed.contains("Surface无效"));
        assertFalse(detailed.contains("实际规格"));
        assertFalse(detailed.contains("最低要求"));
    }

    @Test
    public void testToString_ContainsTypeAndMessage() {
        VideoSpecException ex = new VideoSpecException(
            VideoSpecException.Type.EXTRACTION_FAILED,
            "提取失败"
        );

        String str = ex.toString();

        assertTrue(str.contains("VideoSpecException"));
        assertTrue(str.contains("无法提取Surface规格"));
        assertTrue(str.contains("提取失败"));
    }

    @Test
    public void testType_GetDescription() {
        assertEquals("规格不满足最低要求",
            VideoSpecException.Type.SPEC_NOT_SATISFIED.getDescription());
        assertEquals("无法提取Surface规格",
            VideoSpecException.Type.EXTRACTION_FAILED.getDescription());
        assertEquals("帧率检测失败",
            VideoSpecException.Type.FRAME_RATE_DETECTION_FAILED.getDescription());
        assertEquals("Surface对象无效",
            VideoSpecException.Type.INVALID_SURFACE.getDescription());
    }
}