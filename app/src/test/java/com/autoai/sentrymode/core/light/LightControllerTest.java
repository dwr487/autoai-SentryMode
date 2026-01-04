package com.autoai.sentrymode.core.light;

import android.car.Car;
import android.car.VehicleAreaType;
import android.car.hardware.property.CarPropertyManager;
import android.content.Context;
import android.os.Handler;

import com.autoai.sentrymode.core.statemachine.events.RiskDetectedEvent;

import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * LightController单元测试
 * <p>
 * TODO: 此测试需要 android.car API,在单元测试环境中不可用
 * 需要在集成测试环境或真实设备上运行
 *
 * @author ICC Team
 * @version 1.0
 */
@Ignore("需要 android.car API,在单元测试环境中不可用")
public class LightControllerTest {

    @Mock
    private Context mockContext;

    @Mock
    private Handler mockHandler;

    @Mock
    private Car mockCar;

    @Mock
    private CarPropertyManager mockCarPropertyManager;

    private LightController lightController;

    // CAN信号属性ID (与LightController保持一致)
    private static final int PROPERTY_ICC_SENTI_WARNING_STS = 0x2A01;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        lightController = new LightController(mockContext, mockHandler);
    }

    // ========== 初始化测试 ==========

    @Test
    public void testConstructor() {
        assertNotNull(lightController);
        assertEquals(LightController.WARNING_LEVEL_NONE, lightController.getCurrentWarningLevel());
    }

    @Test
    public void testInit_Success() {
        // init()方法会调用Car.createCar,这里只验证不抛异常
        try {
            lightController.init();
        } catch (Exception e) {
            fail("init() should not throw exception");
        }
    }

    @Test
    public void testRelease_WhenNotInitialized() {
        // release()在未初始化时应该正常执行
        try {
            lightController.release();
        } catch (Exception e) {
            fail("release() should not throw exception");
        }
    }

    // ========== Car Service 生命周期测试 ==========

    @Test
    public void testOnLifecycleChanged_Ready() {
        when(mockCar.getCarManager(Car.PROPERTY_SERVICE)).thenReturn(mockCarPropertyManager);

        lightController.onLifecycleChanged(mockCar, true);

        verify(mockCar).getCarManager(Car.PROPERTY_SERVICE);
    }

    @Test
    public void testOnLifecycleChanged_NotReady() {
        lightController.onLifecycleChanged(mockCar, false);

        // 不应该获取CarManager
        verify(mockCar, never()).getCarManager(anyString());
    }

    // ========== 报警触发测试 ==========

    @Test
    public void testTriggerWarning_LowRisk() {
        // 准备
        setupCarPropertyManager();

        // 执行
        lightController.triggerWarning(RiskDetectedEvent.RiskLevel.LOW);

        // 验证
        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_1)
        );
        assertEquals(LightController.WARNING_LEVEL_1, lightController.getCurrentWarningLevel());
    }

    @Test
    public void testTriggerWarning_HighRisk() {
        // 准备
        setupCarPropertyManager();

        // 执行
        lightController.triggerWarning(RiskDetectedEvent.RiskLevel.HIGH);

        // 验证
        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_2)
        );
        assertEquals(LightController.WARNING_LEVEL_2, lightController.getCurrentWarningLevel());

        // 验证10秒后自动清除的定时器已设置
        ArgumentCaptor<Runnable> runnableCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(mockHandler).postDelayed(runnableCaptor.capture(), eq(10000L));
    }

    @Test
    public void testTriggerWarning_NullLevel() {
        setupCarPropertyManager();

        // null等级应该被忽略
        lightController.triggerWarning(null);

        // 不应发送CAN信号
        verify(mockCarPropertyManager, never()).setProperty(any(), anyInt(), anyInt(), any());
    }

    // ========== 亮屏报警测试 ==========

    @Test
    public void testTriggerScreenOn() {
        setupCarPropertyManager();

        lightController.triggerScreenOn();

        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_1)
        );
        assertEquals(LightController.WARNING_LEVEL_1, lightController.getCurrentWarningLevel());

        // Lv1报警不应设置自动清除定时器
        verify(mockHandler, never()).postDelayed(any(Runnable.class), anyLong());
    }

    // ========== 双闪报警测试 ==========

    @Test
    public void testTriggerEmergencyFlash() {
        setupCarPropertyManager();

        lightController.triggerEmergencyFlash();

        // 验证发送Lv2信号
        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_2)
        );
        assertEquals(LightController.WARNING_LEVEL_2, lightController.getCurrentWarningLevel());

        // 验证10秒后自动清除
        ArgumentCaptor<Runnable> runnableCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(mockHandler).postDelayed(runnableCaptor.capture(), eq(10000L));

        // 模拟定时器执行
        Runnable clearTask = runnableCaptor.getValue();
        assertNotNull(clearTask);
        clearTask.run();

        // 验证清除信号
        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_NONE)
        );
    }

    // ========== 清除报警测试 ==========

    @Test
    public void testClearWarning() {
        setupCarPropertyManager();

        // 先触发报警
        lightController.triggerScreenOn();
        assertEquals(LightController.WARNING_LEVEL_1, lightController.getCurrentWarningLevel());

        // 清除报警
        lightController.clearWarning();

        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_NONE)
        );
        assertEquals(LightController.WARNING_LEVEL_NONE, lightController.getCurrentWarningLevel());
    }

    // ========== CarPropertyManager异常测试 ==========

    @Test
    public void testSendWarningSignal_WhenCarPropertyManagerNull() {
        // 未初始化CarPropertyManager
        lightController.triggerEmergencyFlash();

        // 不应抛异常,静默失败
        assertEquals(LightController.WARNING_LEVEL_NONE, lightController.getCurrentWarningLevel());
    }

    @Test
    public void testSendWarningSignal_ThrowsException() {
        setupCarPropertyManager();

        // 模拟setProperty抛异常
        doThrow(new RuntimeException("CAN bus error"))
                .when(mockCarPropertyManager)
                .setProperty(any(), anyInt(), anyInt(), any());

        // 不应抛出异常,应该捕获并记录日志
        try {
            lightController.triggerEmergencyFlash();
        } catch (Exception e) {
            fail("Should handle exception gracefully");
        }

        // 状态不应改变
        assertEquals(LightController.WARNING_LEVEL_NONE, lightController.getCurrentWarningLevel());
    }

    // ========== 报警等级常量测试 ==========

    @Test
    public void testWarningLevelConstants() {
        assertEquals(0x0, LightController.WARNING_LEVEL_NONE);
        assertEquals(0x1, LightController.WARNING_LEVEL_1);
        assertEquals(0x2, LightController.WARNING_LEVEL_2);
    }

    // ========== 连续报警测试 ==========

    @Test
    public void testConsecutiveWarnings() {
        setupCarPropertyManager();

        // Lv1报警
        lightController.triggerScreenOn();
        assertEquals(LightController.WARNING_LEVEL_1, lightController.getCurrentWarningLevel());

        // 升级到Lv2
        lightController.triggerEmergencyFlash();
        assertEquals(LightController.WARNING_LEVEL_2, lightController.getCurrentWarningLevel());

        // 验证两次setProperty调用
        verify(mockCarPropertyManager, times(2)).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                anyInt()
        );
    }

    // ========== 测试接口测试 ==========

    @Test
    public void testMockTriggerFlash() {
        setupCarPropertyManager();

        lightController.mockTriggerFlash();

        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_2)
        );
    }

    @Test
    public void testMockTriggerScreenOn() {
        setupCarPropertyManager();

        lightController.mockTriggerScreenOn();

        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_1)
        );
    }

    @Test
    public void testMockClearWarning() {
        setupCarPropertyManager();

        lightController.mockClearWarning();

        verify(mockCarPropertyManager).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_NONE)
        );
    }

    // ========== Release测试 ==========

    @Test
    public void testRelease_ClearsWarningWhenActive() {
        setupCarPropertyManager();

        // 触发报警
        lightController.triggerEmergencyFlash();
        assertEquals(LightController.WARNING_LEVEL_2, lightController.getCurrentWarningLevel());

        // Release
        lightController.release();

        // 应该发送清除信号
        verify(mockCarPropertyManager, atLeastOnce()).setProperty(
                eq(Integer.class),
                eq(PROPERTY_ICC_SENTI_WARNING_STS),
                eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL),
                eq(LightController.WARNING_LEVEL_NONE)
        );
    }

    // ========== 辅助方法 ==========

    /**
     * 设置CarPropertyManager mock
     */
    private void setupCarPropertyManager() {
        when(mockCar.getCarManager(Car.PROPERTY_SERVICE)).thenReturn(mockCarPropertyManager);
        lightController.onLifecycleChanged(mockCar, true);
    }
}
