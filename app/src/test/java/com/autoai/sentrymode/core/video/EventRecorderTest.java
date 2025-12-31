package com.autoai.sentrymode.core.video;

import android.media.MediaFormat;
import android.os.Handler;
import android.os.Looper;

import com.autoai.sentrymode.core.storage.StorageManager;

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
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/**
 * EventRecorder 单元测试
 * <p>
 * 测试重点:
 * 1. 2分钟最大时长限制
 * 2. 自动分段重启录制
 * 3. 取消后向延迟定时器
 * 4. 正常事件录制流程
 *
 * @author ICC Team
 * @version 1.0
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class EventRecorderTest {

    private EventRecorder eventRecorder;
    private Handler testHandler;
    private StorageManager mockStorageManager;
    private MediaFormat mockMediaFormat;

    @Before
    public void setUp() {
        // 创建测试 Handler (使用主线程 Looper)
        testHandler = new Handler(Looper.getMainLooper());

        // 创建 Mock StorageManager
        mockStorageManager = new StorageManager() {
            @Override
            public boolean checkSpace(FileType fileType, long requiredBytes) {
                return true; // 总是返回有足够空间
            }
        };

        // 创建 Mock MediaFormat
        mockMediaFormat = new MediaFormat();
        mockMediaFormat.setString(MediaFormat.KEY_MIME, MediaFormat.MIMETYPE_VIDEO_AVC);
        mockMediaFormat.setInteger(MediaFormat.KEY_WIDTH, 1920);
        mockMediaFormat.setInteger(MediaFormat.KEY_HEIGHT, 1080);

        // 创建 EventRecorder 实例
        eventRecorder = new EventRecorder(testHandler, mockStorageManager);
    }

    /**
     * 测试1: 2分钟最大时长自动分段
     * <p>
     * 场景: 事件持续超过2分钟
     * 预期: 自动生成第一个文件,并开启第二个文件录制
     */
    @Test
    public void testMaxDurationAutoSegment() throws InterruptedException {
        System.out.println("\n========== 测试1: 2分钟最大时长自动分段 ==========");

        CountDownLatch latch = new CountDownLatch(2); // 等待2个文件生成
        AtomicInteger fileCount = new AtomicInteger(0);
        List<String> generatedFiles = new ArrayList<>();

        // 准备空的缓存帧 (模拟无前向缓存)
        List<VideoFrame> emptyFrames = new ArrayList<>();

        // 启动事件录制
        eventRecorder.startEventRecording(
                "APH",
                2,
                emptyFrames,
                mockMediaFormat,
                new EventRecorder.EventCallback() {
                    @Override
                    public void onEventFileGenerated(String filePath) {
                        int count = fileCount.incrementAndGet();
                        generatedFiles.add(filePath);
                        System.out.println("文件生成 #" + count + ": " + filePath);
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        System.err.println("录制错误: " + error);
                        fail("Should not error: " + error);
                    }
                }
        );

        // 推进时间: 跳过2分钟 (触发第一次分段)
        ShadowLooper.idleMainLooper(2 * 60 * 1000, TimeUnit.MILLISECONDS);

        // 验证第一个文件生成
        assertEquals("应生成第一个分段文件", 1, fileCount.get());
        assertTrue("应正在录制第二个文件", eventRecorder.isRecording());

        // 推进时间: 再跳过2分钟 (触发第二次分段)
        ShadowLooper.idleMainLooper(2 * 60 * 1000, TimeUnit.MILLISECONDS);

        // 等待所有文件生成
        assertTrue("应在5秒内生成2个文件", latch.await(5, TimeUnit.SECONDS));

        // 验证结果
        assertEquals("应生成2个分段文件", 2, fileCount.get());
        assertEquals("文件列表应包含2个文件", 2, generatedFiles.size());

        System.out.println("✅ 测试通过: 自动分段成功,生成 " + fileCount.get() + " 个文件");
    }

    /**
     * 测试2: 取消后向延迟定时器
     * <p>
     * 场景: 事件结束后15秒内再次触发
     * 预期: 后向延迟定时器被取消,继续录制
     */
    @Test
    public void testCancelBackwardDelay() throws InterruptedException {
        System.out.println("\n========== 测试2: 取消后向延迟定时器 ==========");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> generatedFile = new AtomicReference<>();
        AtomicInteger callbackCount = new AtomicInteger(0);

        List<VideoFrame> emptyFrames = new ArrayList<>();

        // 启动事件录制
        eventRecorder.startEventRecording(
                "APL",
                1,
                emptyFrames,
                mockMediaFormat,
                new EventRecorder.EventCallback() {
                    @Override
                    public void onEventFileGenerated(String filePath) {
                        int count = callbackCount.incrementAndGet();
                        generatedFile.set(filePath);
                        System.out.println("文件生成回调 #" + count + ": " + filePath);
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        fail("Should not error: " + error);
                    }
                }
        );

        // 模拟事件进行10秒
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS);
        System.out.println("事件进行中... (10秒)");

        // 事件结束 (启动15秒后向延迟)
        eventRecorder.endEventRecording();
        System.out.println("事件结束,启动15秒后向延迟");

        // 推进5秒 (还剩10秒后向延迟)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        System.out.println("后向延迟进行中... (5秒)");

        // 在后向延迟期间,取消定时器 (模拟重复触发事件)
        eventRecorder.cancelBackwardDelay();
        System.out.println("⚠️ 取消后向延迟定时器 (模拟新事件触发)");

        // 再推进15秒 (如果定时器未取消,应该会触发回调)
        ShadowLooper.idleMainLooper(15, TimeUnit.SECONDS);
        System.out.println("推进15秒... (验证定时器是否被取消)");

        // 验证: 定时器被取消,不应触发文件生成回调
        assertEquals("不应触发文件生成回调", 0, callbackCount.get());
        assertNull("不应生成文件", generatedFile.get());
        assertTrue("应仍在录制状态", eventRecorder.isRecording());

        System.out.println("✅ 测试通过: 后向延迟定时器成功取消");
    }

    /**
     * 测试3: 正常事件录制流程 (无分段)
     * <p>
     * 场景: 事件持续30秒,正常结束
     * 预期: 生成1个文件,包含15秒后向延迟
     */
    @Test
    public void testNormalEventRecording() throws InterruptedException {
        System.out.println("\n========== 测试3: 正常事件录制流程 ==========");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> generatedFile = new AtomicReference<>();

        List<VideoFrame> emptyFrames = new ArrayList<>();

        // 启动事件录制
        eventRecorder.startEventRecording(
                "APH",
                3,
                emptyFrames,
                mockMediaFormat,
                new EventRecorder.EventCallback() {
                    @Override
                    public void onEventFileGenerated(String filePath) {
                        generatedFile.set(filePath);
                        System.out.println("文件生成: " + filePath);
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        fail("Should not error: " + error);
                    }
                }
        );

        // 模拟事件进行30秒
        ShadowLooper.idleMainLooper(30, TimeUnit.SECONDS);
        System.out.println("事件进行中... (30秒)");

        // 事件结束
        eventRecorder.endEventRecording();
        System.out.println("事件结束,启动15秒后向延迟");

        // 推进15秒 (后向延迟)
        ShadowLooper.idleMainLooper(15, TimeUnit.SECONDS);
        System.out.println("后向延迟完成 (15秒)");

        // 等待文件生成
        assertTrue("应在5秒内生成文件", latch.await(5, TimeUnit.SECONDS));

        // 验证结果
        assertNotNull("应生成文件", generatedFile.get());
        assertTrue("文件路径应包含 APH", generatedFile.get().contains("APH"));
        assertTrue("文件路径应包含 L3", generatedFile.get().contains("L3"));
        assertFalse("应停止录制", eventRecorder.isRecording());

        System.out.println("✅ 测试通过: 正常事件录制成功");
    }

    /**
     * 测试4: 事件录制期间手动停止
     * <p>
     * 场景: 事件进行中手动停止
     * 预期: 立即生成文件,取消所有定时器
     */
    @Test
    public void testManualStopDuringRecording() throws InterruptedException {
        System.out.println("\n========== 测试4: 事件录制期间手动停止 ==========");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> generatedFile = new AtomicReference<>();

        List<VideoFrame> emptyFrames = new ArrayList<>();

        // 启动事件录制
        eventRecorder.startEventRecording(
                "APL",
                2,
                emptyFrames,
                mockMediaFormat,
                new EventRecorder.EventCallback() {
                    @Override
                    public void onEventFileGenerated(String filePath) {
                        generatedFile.set(filePath);
                        System.out.println("文件生成: " + filePath);
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        fail("Should not error: " + error);
                    }
                }
        );

        // 模拟事件进行20秒
        ShadowLooper.idleMainLooper(20, TimeUnit.SECONDS);
        System.out.println("事件进行中... (20秒)");

        // 手动停止
        eventRecorder.stopEventRecording();
        System.out.println("手动停止录制");

        // 等待文件生成
        assertTrue("应在5秒内生成文件", latch.await(5, TimeUnit.SECONDS));

        // 验证结果
        assertNotNull("应生成文件", generatedFile.get());
        assertFalse("应停止录制", eventRecorder.isRecording());

        System.out.println("✅ 测试通过: 手动停止成功");
    }

    /**
     * 测试5: 2分钟定时器在停止时正确取消
     * <p>
     * 场景: 事件进行1分钟后手动停止
     * 预期: 2分钟定时器被取消,不触发分段
     */
    @Test
    public void testMaxDurationTimerCanceledOnStop() throws InterruptedException {
        System.out.println("\n========== 测试5: 2分钟定时器在停止时正确取消 ==========");

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger fileCount = new AtomicInteger(0);

        List<VideoFrame> emptyFrames = new ArrayList<>();

        // 启动事件录制
        eventRecorder.startEventRecording(
                "APH",
                2,
                emptyFrames,
                mockMediaFormat,
                new EventRecorder.EventCallback() {
                    @Override
                    public void onEventFileGenerated(String filePath) {
                        int count = fileCount.incrementAndGet();
                        System.out.println("文件生成 #" + count + ": " + filePath);
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        fail("Should not error: " + error);
                    }
                }
        );

        // 模拟事件进行1分钟
        ShadowLooper.idleMainLooper(60, TimeUnit.SECONDS);
        System.out.println("事件进行中... (1分钟)");

        // 手动停止
        eventRecorder.stopEventRecording();
        System.out.println("手动停止录制 (应取消2分钟定时器)");

        // 推进时间: 跳过额外2分钟
        ShadowLooper.idleMainLooper(2 * 60, TimeUnit.SECONDS);
        System.out.println("推进2分钟... (验证定时器是否被取消)");

        // 验证结果
        assertEquals("应只生成1个文件", 1, fileCount.get());
        assertFalse("应停止录制", eventRecorder.isRecording());

        System.out.println("✅ 测试通过: 2分钟定时器成功取消");
    }

    /**
     * 测试6: 连续多次分段 (事件持续5分钟)
     * <p>
     * 场景: 事件持续5分钟
     * 预期: 生成3个分段文件 (2min + 2min + 1min)
     */
    @Test
    public void testMultipleSegments() throws InterruptedException {
        System.out.println("\n========== 测试6: 连续多次分段 (5分钟事件) ==========");

        CountDownLatch latch = new CountDownLatch(3);
        AtomicInteger fileCount = new AtomicInteger(0);
        List<String> generatedFiles = new ArrayList<>();

        List<VideoFrame> emptyFrames = new ArrayList<>();

        // 启动事件录制
        eventRecorder.startEventRecording(
                "APH",
                3,
                emptyFrames,
                mockMediaFormat,
                new EventRecorder.EventCallback() {
                    @Override
                    public void onEventFileGenerated(String filePath) {
                        int count = fileCount.incrementAndGet();
                        generatedFiles.add(filePath);
                        System.out.println("分段文件 #" + count + ": " + filePath);
                        latch.countDown();
                    }

                    @Override
                    public void onError(String error) {
                        System.err.println("录制错误: " + error);
                    }
                }
        );

        // 推进时间: 5分钟 (应触发2次自动分段)
        ShadowLooper.idleMainLooper(5 * 60, TimeUnit.SECONDS);
        System.out.println("推进5分钟... (应触发2次分段)");

        // 手动停止 (生成第3个文件)
        eventRecorder.stopEventRecording();
        System.out.println("手动停止,生成最后一个分段");

        // 等待所有文件生成
        assertTrue("应在5秒内生成3个文件", latch.await(5, TimeUnit.SECONDS));

        // 验证结果
        assertEquals("应生成3个分段文件", 3, fileCount.get());
        assertEquals("文件列表应包含3个文件", 3, generatedFiles.size());

        System.out.println("✅ 测试通过: 连续分段成功,生成 " + fileCount.get() + " 个文件");
    }
}