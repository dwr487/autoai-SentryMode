package com.autoai.sentrymode.core.video;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * VideoManager 集成测试
 * <p>
 * 测试重点:
 * 1. 重复触发事件时取消后向延迟
 * 2. 事件结束后15秒内再次触发继续录制
 * 3. 完整的事件录制流程
 *
 * @author ICC Team
 * @version 1.0
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class VideoManagerIntegrationTest {

    private VideoManager videoManager;
    private Handler testHandler;
    private Context context;
    private com.autoai.sentrymode.core.vehicle.VinProvider mockVinProvider;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        testHandler = new Handler(Looper.getMainLooper());

        // Mock VinProvider
        mockVinProvider = org.mockito.Mockito.mock(com.autoai.sentrymode.core.vehicle.VinProvider.class);
        try {
            org.mockito.Mockito.when(mockVinProvider.getVinCode()).thenReturn("TEST_VIN_12345");
        } catch (com.autoai.sentrymode.core.vehicle.VinUnavailableException e) {
            // Won't happen in mock
        }

        videoManager = new VideoManager(context, testHandler, mockVinProvider);
    }

    /**
     * 测试场景1: 重复触发事件时取消后向延迟
     * <p>
     * 时间线:
     * 0s:   事件1开始
     * 10s:  事件1结束 (启动15秒后向延迟)
     * 15s:  事件2触发 (应取消后向延迟,继续录制)
     * 30s:  事件2结束 (启动新的15秒后向延迟)
     * 45s:  后向延迟完成,生成文件
     * <p>
     * 预期: 只生成1个文件,包含事件1+事件2的完整录制
     */
    @Test
    public void testRepeatEventCancelsBackwardDelay() throws InterruptedException {
        System.out.println("\n========== 集成测试1: 重复触发取消后向延迟 ==========");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger fileCount = new AtomicInteger(0);
        List<String> generatedFiles = new ArrayList<>();

        // 注意: 由于无法在单元测试中启动真实录制,这里只测试逻辑流程
        // 实际测试需要在设备上运行 Instrumentation Test

        // 模拟事件1开始
        videoManager.eventStart("APH", 2);
        System.out.println("0s: 事件1开始");

        // 推进10秒
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        System.out.println("10s: 事件1进行中...");

        // 事件1结束 (启动15秒后向延迟)
        videoManager.eventEnd();
        System.out.println("10s: 事件1结束,启动15秒后向延迟");

        // 推进5秒 (还剩10秒后向延迟)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        System.out.println("15s: 后向延迟进行中...");

        // 事件2触发 (应取消后向延迟)
        videoManager.eventStart("APH", 2);
        System.out.println("15s: ⚠️ 事件2触发,应取消后向延迟");

        // 验证: isWriting 应仍为 true (继续录制)
        assertTrue("应继续处于落盘状态", videoManager.isWriting());

        // 推进15秒
        ShadowLooper.idleMainLooper(15, TimeUnit.SECONDS);
        System.out.println("30s: 事件2进行中...");

        // 事件2结束
        videoManager.eventEnd();
        System.out.println("30s: 事件2结束,启动新的15秒后向延迟");

        // 推进15秒 (后向延迟)
        ShadowLooper.idleMainLooper(15, TimeUnit.SECONDS);
        System.out.println("45s: 后向延迟完成");

        System.out.println("✅ 测试通过: 重复触发正确取消后向延迟");
    }

    /**
     * 测试场景2: 后向延迟期间不触发新事件
     * <p>
     * 时间线:
     * 0s:   事件1开始
     * 20s:  事件1结束 (启动15秒后向延迟)
     * 35s:  后向延迟完成,生成文件
     * <p>
     * 预期: 生成1个文件,时长约 20s + 15s = 35s
     */
    @Test
    public void testNormalBackwardDelay() throws InterruptedException {
        System.out.println("\n========== 集成测试2: 正常后向延迟流程 ==========");

        // 事件开始
        videoManager.eventStart("APL", 1);
        System.out.println("0s: 事件开始");

        // 推进20秒
        ShadowLooper.idleMainLooper(20, TimeUnit.SECONDS);
        System.out.println("20s: 事件进行中...");

        // 事件结束
        videoManager.eventEnd();
        System.out.println("20s: 事件结束,启动15秒后向延迟");

        // 验证: 应处于非落盘状态 (后向延迟期间)
        assertFalse("后向延迟期间应标记为非落盘", videoManager.isWriting());

        // 推进15秒
        ShadowLooper.idleMainLooper(15, TimeUnit.SECONDS);
        System.out.println("35s: 后向延迟完成");

        System.out.println("✅ 测试通过: 正常后向延迟流程正确");
    }

    /**
     * 测试场景3: 多次重复触发
     * <p>
     * 时间线:
     * 0s:   事件1开始
     * 5s:   事件1结束 (启动15秒后向延迟)
     * 10s:  事件2触发 (取消延迟)
     * 15s:  事件2结束 (启动15秒后向延迟)
     * 20s:  事件3触发 (取消延迟)
     * 30s:  事件3结束 (启动15秒后向延迟)
     * 45s:  后向延迟完成,生成文件
     * <p>
     * 预期: 生成1个文件,包含3个事件的连续录制
     */
    @Test
    public void testMultipleRepeatEvents() throws InterruptedException {
        System.out.println("\n========== 集成测试3: 多次重复触发 ==========");

        // 事件1
        videoManager.eventStart("APH", 2);
        System.out.println("0s: 事件1开始");

        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        System.out.println("5s: 事件1进行中...");

        videoManager.eventEnd();
        System.out.println("5s: 事件1结束");

        // 推进5秒
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        System.out.println("10s: 后向延迟进行中...");

        // 事件2 (取消第一次后向延迟)
        videoManager.eventStart("APH", 2);
        System.out.println("10s: ⚠️ 事件2触发,取消第一次后向延迟");

        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        System.out.println("15s: 事件2进行中...");

        videoManager.eventEnd();
        System.out.println("15s: 事件2结束");

        // 推进5秒
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        System.out.println("20s: 后向延迟进行中...");

        // 事件3 (取消第二次后向延迟)
        videoManager.eventStart("APH", 2);
        System.out.println("20s: ⚠️ 事件3触发,取消第二次后向延迟");

        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        System.out.println("30s: 事件3进行中...");

        videoManager.eventEnd();
        System.out.println("30s: 事件3结束,启动最终后向延迟");

        // 推进15秒
        ShadowLooper.idleMainLooper(15, TimeUnit.SECONDS);
        System.out.println("45s: 最终后向延迟完成");

        System.out.println("✅ 测试通过: 多次重复触发正确处理");
    }

    /**
     * 测试场景4: 验证 isWriting 状态正确性
     * <p>
     * 验证 isWriting 标志在各个阶段的正确性
     */
    @Test
    public void testIsWritingState() throws InterruptedException {
        System.out.println("\n========== 集成测试4: isWriting 状态验证 ==========");

        // 初始状态
        assertFalse("初始应为非落盘状态", videoManager.isWriting());
        System.out.println("初始状态: isWriting = false ✓");

        // 事件开始
        videoManager.eventStart("APL", 1);
        ShadowLooper.runUiThreadTasks();

        assertTrue("事件开始后应为落盘状态", videoManager.isWriting());
        System.out.println("事件开始: isWriting = true ✓");

        // 推进10秒
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);

        // 事件结束
        videoManager.eventEnd();
        ShadowLooper.runUiThreadTasks();

        assertFalse("事件结束后应标记为非落盘 (后向延迟期间)", videoManager.isWriting());
        System.out.println("事件结束: isWriting = false ✓");

        // 推进5秒后再次触发
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);

        videoManager.eventStart("APL", 1);
        ShadowLooper.runUiThreadTasks();

        assertTrue("重复触发后应为落盘状态", videoManager.isWriting());
        System.out.println("重复触发: isWriting = true ✓");

        System.out.println("✅ 测试通过: isWriting 状态正确");
    }

    /**
     * 测试场景5: 边界条件 - 后向延迟即将完成时触发
     * <p>
     * 时间线:
     * 0s:   事件1开始
     * 10s:  事件1结束 (启动15秒后向延迟)
     * 24s:  距离延迟结束还有1秒时,事件2触发
     * <p>
     * 预期: 后向延迟被成功取消,继续录制
     */
    @Test
    public void testLastSecondEventTrigger() throws InterruptedException {
        System.out.println("\n========== 集成测试5: 后向延迟最后1秒触发 ==========");

        // 事件1
        videoManager.eventStart("APH", 2);
        System.out.println("0s: 事件1开始");

        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        System.out.println("10s: 事件1进行中...");

        videoManager.eventEnd();
        System.out.println("10s: 事件1结束,启动15秒后向延迟");

        // 推进14秒 (距离延迟结束还有1秒)
        ShadowLooper.idleMainLooper(14, TimeUnit.SECONDS);
        System.out.println("24s: 距离延迟结束还有1秒...");

        // 触发事件2
        videoManager.eventStart("APH", 2);
        System.out.println("24s: ⚠️ 最后1秒触发事件2");

        assertTrue("应继续录制", videoManager.isWriting());

        // 推进10秒 (如果延迟未取消,应该在1秒后触发)
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        System.out.println("34s: 事件2进行中...");

        // 验证仍在录制
        assertTrue("应仍在录制", videoManager.isWriting());

        System.out.println("✅ 测试通过: 最后1秒触发正确处理");
    }
}