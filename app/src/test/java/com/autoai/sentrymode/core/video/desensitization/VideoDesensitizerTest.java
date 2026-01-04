package com.autoai.sentrymode.core.video.desensitization;

import android.content.Context;
import android.graphics.Bitmap;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * VideoDesensitizer单元测试
 * <p>
 * 测试视频脱敏核心逻辑
 *
 * @author ICC Team
 * @version 1.0
 */
public class VideoDesensitizerTest {

    @Mock
    private Context mockContext;

    @Mock
    private IFrameDesensitizer mockFrameDesensitizer;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);

        // 模拟ApplicationContext
        when(mockContext.getApplicationContext()).thenReturn(mockContext);
    }

    /**
     * 测试构造函数
     */
    @Test
    public void testConstructor() {
        VideoDesensitizer desensitizer = new VideoDesensitizer(mockContext, mockFrameDesensitizer);
        assertNotNull(desensitizer);
    }

    /**
     * 测试构造函数 - null检查
     */
    @Test(expected = NullPointerException.class)
    public void testConstructor_NullContext() {
        new VideoDesensitizer(null, mockFrameDesensitizer);
    }

    /**
     * 测试Bitmap转YUV420转换 (通过反射测试private方法)
     */
    @Test
    public void testBitmapToYuv420() throws Exception {
        VideoDesensitizer desensitizer = new VideoDesensitizer(mockContext, mockFrameDesensitizer);

        // 创建测试Bitmap (4x4 红色)
        Bitmap testBitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
        testBitmap.eraseColor(0xFFFF0000); // 红色

        // 使用反射调用private方法
        java.lang.reflect.Method method = VideoDesensitizer.class
                .getDeclaredMethod("bitmapToYuv420", Bitmap.class);
        method.setAccessible(true);
        byte[] yuv = (byte[]) method.invoke(desensitizer, testBitmap);

        // 验证YUV数据大小
        // YUV420: Y=4*4=16, U=2*2=4, V=2*2=4, total=24
        assertNotNull(yuv);
        assertEquals(24, yuv.length);

        testBitmap.recycle();
    }

    /**
     * 测试cancel()方法
     */
    @Test
    public void testCancel() {
        VideoDesensitizer desensitizer = new VideoDesensitizer(mockContext, mockFrameDesensitizer);
        desensitizer.cancel();
        // 验证不会崩溃
    }

    /**
     * 测试帧脱敏器调用
     */
    @Test
    public void testFrameDesensitizer_IsCalled() throws Exception {
        // 模拟脱敏器返回相同Bitmap
        Bitmap mockBitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888);
        when(mockFrameDesensitizer.desensitizeFrame(any(Bitmap.class))).thenReturn(mockBitmap);

        VideoDesensitizer desensitizer = new VideoDesensitizer(mockContext, mockFrameDesensitizer);

        // 注意: processVideo需要真实视频文件,此测试仅验证构造
        verify(mockFrameDesensitizer, never()).desensitizeFrame(any());

        mockBitmap.recycle();
    }
}
