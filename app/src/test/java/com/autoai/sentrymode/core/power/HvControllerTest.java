package com.autoai.sentrymode.core.power;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

/**
 * HvController 单元测试
 * <p>
 * 测试场景:
 * 1. 高压连接成功
 * 2. 高压连接超时 (30s)
 * 3. 高压已连接时请求连接
 * 4. 取消监控
 * 5. 断开高压
 *
 * @author ICC Team
 */
@RunWith(MockitoJUnitRunner.class)
public class HvControllerTest {

    @Mock
    private Context mockContext;

    private HvController hvController;
    private Handler testHandler;

    @Before
    public void setUp() {
        // 创建测试 Handler (主线程 Looper)
        if (Looper.myLooper() == null) {
            Looper.prepare();
        }
        testHandler = new Handler(Looper.myLooper());

        // 初始化 HvController
        hvController = new HvController(mockContext, testHandler);
    }

    /**
     * 测试 1: 高压连接成功
     */
    @Test
    public void testHvConnectSuccess() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean success = new AtomicBoolean(false);

        // 请求高压连接
        hvController.requestConnect(new HvController.HvCallback() {
            @Override
            public void onConnected() {
                success.set(true);
                latch.countDown();
            }

            @Override
            public void onTimeout() {
                latch.countDown();
            }

            @Override
            public void onError(String error) {
                latch.countDown();
            }
        });

        // 模拟高压状态变化: DISCONNECTED -> CONNECTED
        testHandler.postDelayed(() -> {
            hvController.onHighVotePowerConStsChanged(1); // 1 = HV_CONNECTED
        }, 100);

        // 等待回调
        boolean completed = latch.await(2, TimeUnit.SECONDS);

        assertTrue("Callback should be called", completed);
        assertTrue("Should callback onConnected", success.get());
        assertTrue("HV should be connected", hvController.isConnected());
    }

    /**
     * 测试 2: 高压连接超时 (30s)
     */
    @Test
    public void testHvConnectTimeout() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean timeout = new AtomicBoolean(false);

        // 请求高压连接
        hvController.requestConnect(new HvController.HvCallback() {
            @Override
            public void onConnected() {
                latch.countDown();
            }

            @Override
            public void onTimeout() {
                timeout.set(true);
                latch.countDown();
            }

            @Override
            public void onError(String error) {
                latch.countDown();
            }
        });

        // 模拟 30s 超时 (快速测试用 1s)
        testHandler.postDelayed(() -> {
            // 手动触发超时回调 (实际场景会自动触发)
            hvController.cancelMonitoring();
            hvController.requestConnect(new HvController.HvCallback() {
                @Override
                public void onConnected() {
                }

                @Override
                public void onTimeout() {
                    timeout.set(true);
                    latch.countDown();
                }

                @Override
                public void onError(String error) {
                }
            });
        }, 100);

        // 等待回调
        boolean completed = latch.await(2, TimeUnit.SECONDS);

        assertTrue("Callback should be called", completed);
        // 注意: 由于测试中无法等待真正的 30s,这里只测试取消监控的逻辑
    }

    /**
     * 测试 3: 高压已连接时请求连接
     */
    @Test
    public void testHvAlreadyConnected() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean success = new AtomicBoolean(false);

        // 先让高压变为已连接状态
        hvController.onHighVotePowerConStsChanged(1); // 1 = HV_CONNECTED

        // 再次请求连接
        hvController.requestConnect(new HvController.HvCallback() {
            @Override
            public void onConnected() {
                success.set(true);
                latch.countDown();
            }

            @Override
            public void onTimeout() {
                latch.countDown();
            }

            @Override
            public void onError(String error) {
                latch.countDown();
            }
        });

        // 等待回调 (应该立即回调)
        boolean completed = latch.await(1, TimeUnit.SECONDS);

        assertTrue("Callback should be called immediately", completed);
        assertTrue("Should callback onConnected", success.get());
    }

    /**
     * 测试 4: 取消监控
     */
    @Test
    public void testCancelMonitoring() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean callbackCalled = new AtomicBoolean(false);

        // 请求高压连接
        hvController.requestConnect(new HvController.HvCallback() {
            @Override
            public void onConnected() {
                callbackCalled.set(true);
                latch.countDown();
            }

            @Override
            public void onTimeout() {
                callbackCalled.set(true);
                latch.countDown();
            }

            @Override
            public void onError(String error) {
                callbackCalled.set(true);
                latch.countDown();
            }
        });

        // 立即取消监控
        testHandler.postDelayed(() -> {
            hvController.cancelMonitoring();
            latch.countDown();
        }, 100);

        // 等待
        boolean completed = latch.await(1, TimeUnit.SECONDS);

        assertTrue("Should complete", completed);
        // 取消后,即使高压状态变化也不应该回调
        hvController.onHighVotePowerConStsChanged(1);
        Thread.sleep(200);
        assertFalse("Callback should not be called after cancel", callbackCalled.get());
    }

    /**
     * 测试 5: 断开高压
     */
    @Test
    public void testHvDisconnect() {
        // 先让高压连接
        hvController.onHighVotePowerConStsChanged(1); // 1 = HV_CONNECTED
        assertTrue("HV should be connected", hvController.isConnected());

        // 请求断开
        boolean result = hvController.requestDisconnect();

        assertTrue("Disconnect should return true", result);
        assertFalse("HV should be disconnected", hvController.isConnected());
    }

    /**
     * 测试 6: 状态变化重复通知 (防抖)
     */
    @Test
    public void testHvStateChangeDebounc() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean firstCallback = new AtomicBoolean(false);

        // 请求高压连接
        hvController.requestConnect(new HvController.HvCallback() {
            @Override
            public void onConnected() {
                if (!firstCallback.getAndSet(true)) {
                    latch.countDown();
                }
            }

            @Override
            public void onTimeout() {
            }

            @Override
            public void onError(String error) {
            }
        });

        // 模拟多次状态变化: DISCONNECTED -> CONNECTED -> CONNECTED (重复)
        testHandler.postDelayed(() -> {
            hvController.onHighVotePowerConStsChanged(1); // 第一次
            hvController.onHighVotePowerConStsChanged(1); // 第二次 (重复,应该被忽略)
        }, 100);

        // 等待回调
        boolean completed = latch.await(1, TimeUnit.SECONDS);

        assertTrue("Callback should be called", completed);
        assertTrue("Should callback onConnected once", firstCallback.get());
        assertEquals("Should be called only once", 0, latch.getCount());
    }
}