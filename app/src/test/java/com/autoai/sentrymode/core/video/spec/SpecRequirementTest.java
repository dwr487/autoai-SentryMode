package com.autoai.sentrymode.core.video.spec;

import org.junit.Test;
import static org.junit.Assert.*;

/**
 * SpecRequirement单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class SpecRequirementTest {

    @Test
    public void testConstructor_ValidParameters() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertEquals(1920, spec.getMinWidth());
        assertEquals(1280, spec.getMinHeight());
        assertEquals(20, spec.getMinFps());
        assertEquals("H.264", spec.getCodec());
        assertEquals("单路高清", spec.getDescription());
    }

    @Test
    public void testConstructor_NullDescription_UsesDefault() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", null);

        assertEquals("未命名规格", spec.getDescription());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_InvalidWidth_ThrowsException() {
        new SpecRequirement(0, 1280, 20, "H.264", "测试");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_InvalidHeight_ThrowsException() {
        new SpecRequirement(1920, -1, 20, "H.264", "测试");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_InvalidFps_ThrowsException() {
        new SpecRequirement(1920, 1280, 0, "H.264", "测试");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_NullCodec_ThrowsException() {
        new SpecRequirement(1920, 1280, 20, null, "测试");
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_EmptyCodec_ThrowsException() {
        new SpecRequirement(1920, 1280, 20, "", "测试");
    }

    @Test
    public void testIsSatisfiedBy_ExactMatch() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertTrue(spec.isSatisfiedBy(1920, 1280, 20));
    }

    @Test
    public void testIsSatisfiedBy_HigherResolution() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertTrue(spec.isSatisfiedBy(3840, 2560, 20));
    }

    @Test
    public void testIsSatisfiedBy_HigherFrameRate() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertTrue(spec.isSatisfiedBy(1920, 1280, 30));
    }

    @Test
    public void testIsSatisfiedBy_LowerWidth_Fails() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertFalse(spec.isSatisfiedBy(1280, 1280, 20));
    }

    @Test
    public void testIsSatisfiedBy_LowerHeight_Fails() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertFalse(spec.isSatisfiedBy(1920, 960, 20));
    }

    @Test
    public void testIsSatisfiedBy_LowerFps_Fails() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertFalse(spec.isSatisfiedBy(1920, 1280, 15));
    }

    @Test
    public void testEquals_SameSpecs() {
        SpecRequirement spec1 = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SpecRequirement spec2 = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertEquals(spec1, spec2);
    }

    @Test
    public void testEquals_DifferentDescription_StillEqual() {
        SpecRequirement spec1 = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SpecRequirement spec2 = new SpecRequirement(1920, 1280, 20, "H.264", "不同描述");

        assertEquals(spec1, spec2);
    }

    @Test
    public void testEquals_DifferentWidth_NotEqual() {
        SpecRequirement spec1 = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SpecRequirement spec2 = new SpecRequirement(3840, 1280, 20, "H.264", "单路高清");

        assertNotEquals(spec1, spec2);
    }

    @Test
    public void testHashCode_SameSpecs() {
        SpecRequirement spec1 = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        SpecRequirement spec2 = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");

        assertEquals(spec1.hashCode(), spec2.hashCode());
    }

    @Test
    public void testToString_ContainsAllInfo() {
        SpecRequirement spec = new SpecRequirement(1920, 1280, 20, "H.264", "单路高清");
        String str = spec.toString();

        assertTrue(str.contains("单路高清"));
        assertTrue(str.contains("1920"));
        assertTrue(str.contains("1280"));
        assertTrue(str.contains("20"));
        assertTrue(str.contains("H.264"));
    }
}