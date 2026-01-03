package com.autoai.sentrymode.core.video.spec;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * SurfaceSpec单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class SurfaceSpecTest {

    @Test
    public void testConstructor_ValidParameters() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1280, 20);

        assertEquals(1920, spec.getWidth());
        assertEquals(1280, spec.getHeight());
        assertEquals(20, spec.getFps());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_InvalidWidth_ThrowsException() {
        new SurfaceSpec(0, 1280, 20);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_NegativeWidth_ThrowsException() {
        new SurfaceSpec(-1920, 1280, 20);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_InvalidHeight_ThrowsException() {
        new SurfaceSpec(1920, 0, 20);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_NegativeHeight_ThrowsException() {
        new SurfaceSpec(1920, -1280, 20);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_InvalidFps_ThrowsException() {
        new SurfaceSpec(1920, 1280, 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_NegativeFps_ThrowsException() {
        new SurfaceSpec(1920, 1280, -20);
    }

    @Test
    public void testGetTotalPixels() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1280, 20);

        assertEquals(1920 * 1280, spec.getTotalPixels());
    }

    @Test
    public void testGetTotalPixels_4K() {
        SurfaceSpec spec = new SurfaceSpec(3840, 2560, 20);

        assertEquals(3840 * 2560, spec.getTotalPixels());
    }

    @Test
    public void testMeets_ExactMatch() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1280, 20);

        assertTrue(spec.meets(1920, 1280, 20));
    }

    @Test
    public void testMeets_HigherThanRequirement() {
        SurfaceSpec spec = new SurfaceSpec(3840, 2560, 30);

        assertTrue(spec.meets(1920, 1280, 20));
    }

    @Test
    public void testMeets_LowerWidth_Fails() {
        SurfaceSpec spec = new SurfaceSpec(1280, 1280, 20);

        assertFalse(spec.meets(1920, 1280, 20));
    }

    @Test
    public void testMeets_LowerHeight_Fails() {
        SurfaceSpec spec = new SurfaceSpec(1920, 960, 20);

        assertFalse(spec.meets(1920, 1280, 20));
    }

    @Test
    public void testMeets_LowerFps_Fails() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1280, 15);

        assertFalse(spec.meets(1920, 1280, 20));
    }

    @Test
    public void testGetAspectRatio_16x9() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1080, 30);

        assertEquals(1920.0f / 1080.0f, spec.getAspectRatio(), 0.01f);
    }

    @Test
    public void testGetAspectRatio_4x3() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1440, 20);

        assertEquals(1920.0f / 1440.0f, spec.getAspectRatio(), 0.01f);
    }

    @Test
    public void testEquals_SameSpecs() {
        SurfaceSpec spec1 = new SurfaceSpec(1920, 1280, 20);
        SurfaceSpec spec2 = new SurfaceSpec(1920, 1280, 20);

        assertEquals(spec1, spec2);
    }

    @Test
    public void testEquals_DifferentWidth_NotEqual() {
        SurfaceSpec spec1 = new SurfaceSpec(1920, 1280, 20);
        SurfaceSpec spec2 = new SurfaceSpec(3840, 1280, 20);

        assertNotEquals(spec1, spec2);
    }

    @Test
    public void testEquals_DifferentHeight_NotEqual() {
        SurfaceSpec spec1 = new SurfaceSpec(1920, 1280, 20);
        SurfaceSpec spec2 = new SurfaceSpec(1920, 2560, 20);

        assertNotEquals(spec1, spec2);
    }

    @Test
    public void testEquals_DifferentFps_NotEqual() {
        SurfaceSpec spec1 = new SurfaceSpec(1920, 1280, 20);
        SurfaceSpec spec2 = new SurfaceSpec(1920, 1280, 30);

        assertNotEquals(spec1, spec2);
    }

    @Test
    public void testHashCode_SameSpecs() {
        SurfaceSpec spec1 = new SurfaceSpec(1920, 1280, 20);
        SurfaceSpec spec2 = new SurfaceSpec(1920, 1280, 20);

        assertEquals(spec1.hashCode(), spec2.hashCode());
    }

    @Test
    public void testToString_Format() {
        SurfaceSpec spec = new SurfaceSpec(1920, 1280, 20);

        assertEquals("1920×1280@20fps", spec.toString());
    }

    @Test
    public void testToString_4K() {
        SurfaceSpec spec = new SurfaceSpec(3840, 2560, 30);

        assertEquals("3840×2560@30fps", spec.toString());
    }
}