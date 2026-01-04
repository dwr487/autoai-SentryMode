package com.autoai.sentrymode.core.vehicle;

import android.car.Car;
import android.car.VehicleAreaType;
import android.car.VehiclePropertyIds;
import android.car.hardware.CarPropertyValue;
import android.car.hardware.property.CarPropertyManager;

import org.junit.Before;
import org.junit.Ignore;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * VinProvider单元测试
 * <p>
 * TODO: 此测试需要 android.car API,在单元测试环境中不可用
 * 需要在集成测试环境或真实设备上运行
 *
 * @author ICC Team
 * @version 1.0
 */
@Ignore("需要 android.car API,在单元测试环境中不可用")
public class VinProviderTest {

    @Mock
    private Car mockCar;

    @Mock
    private CarPropertyManager mockPropertyManager;

    @Mock
    private CarPropertyValue<String> mockPropertyValue;

    private VinProvider vinProvider;

    // 有效的测试VIN码
    private static final String VALID_VIN = "LSVAA1234ABCD5678";
    private static final String ANOTHER_VALID_VIN = "1HGBH41JXMN109186";

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);

        when(mockCar.getCarManager(Car.PROPERTY_SERVICE)).thenReturn(mockPropertyManager);
    }

    // ========== 构造函数测试 ==========

    @Test
    public void testConstructor_ValidCar() {
        vinProvider = new VinProvider(mockCar);
        assertNotNull(vinProvider);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testConstructor_NullCar_ThrowsException() {
        new VinProvider(null);
    }

    @Test(expected = IllegalStateException.class)
    public void testConstructor_NullPropertyManager_ThrowsException() {
        when(mockCar.getCarManager(Car.PROPERTY_SERVICE)).thenReturn(null);
        new VinProvider(mockCar);
    }

    // ========== VIN码获取测试 ==========

    @Test
    public void testGetVinCode_Success() throws VinUnavailableException {
        // 配置mock返回有效VIN
        when(mockPropertyManager.getProperty(
            eq(VehiclePropertyIds.INFO_VIN),
            eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL)
        )).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(VALID_VIN);

        vinProvider = new VinProvider(mockCar);
        String vin = vinProvider.getVinCode();

        assertEquals(VALID_VIN, vin);
        verify(mockPropertyManager, times(1)).getProperty(anyInt(), anyInt());
    }

    @Test
    public void testGetVinCode_Cache() throws VinUnavailableException {
        // 配置mock返回有效VIN
        when(mockPropertyManager.getProperty(
            eq(VehiclePropertyIds.INFO_VIN),
            eq(VehicleAreaType.VEHICLE_AREA_TYPE_GLOBAL)
        )).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(VALID_VIN);

        vinProvider = new VinProvider(mockCar);

        // 第一次调用
        String vin1 = vinProvider.getVinCode();
        // 第二次调用 (应从缓存获取)
        String vin2 = vinProvider.getVinCode();

        assertEquals(VALID_VIN, vin1);
        assertEquals(VALID_VIN, vin2);
        // 只应调用一次getProperty
        verify(mockPropertyManager, times(1)).getProperty(anyInt(), anyInt());
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_NullProperty_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(null);

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_EmptyVin_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("");

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_NullVin_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(null);

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_WhitespaceOnly_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("   ");

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_InvalidLength_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("LSVAA123");  // 只有8位

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_ContainsInvalidChars_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("LSVAA1234IOCQ5678");  // 包含I/O/Q

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_Lowercase_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("lsvaa1234abcd5678");  // 小写字母

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    @Test(expected = VinUnavailableException.class)
    public void testGetVinCode_ReadException_ThrowsException() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt()))
            .thenThrow(new RuntimeException("Permission denied"));

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();
    }

    // ========== VIN码可用性测试 ==========

    @Test
    public void testIsVinAvailable_True() {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(VALID_VIN);

        vinProvider = new VinProvider(mockCar);
        assertTrue(vinProvider.isVinAvailable());
    }

    @Test
    public void testIsVinAvailable_False() {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("INVALID");  // 无效VIN

        vinProvider = new VinProvider(mockCar);
        assertFalse(vinProvider.isVinAvailable());
    }

    // ========== 缓存测试 ==========

    @Test
    public void testClearCache() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(VALID_VIN);

        vinProvider = new VinProvider(mockCar);

        // 第一次获取
        String vin1 = vinProvider.getVinCode();
        assertEquals(VALID_VIN, vin1);

        // 清除缓存
        vinProvider.clearCache();

        // 第二次获取 (应重新读取)
        when(mockPropertyValue.getValue()).thenReturn(ANOTHER_VALID_VIN);
        String vin2 = vinProvider.getVinCode();

        assertEquals(ANOTHER_VALID_VIN, vin2);
        // 应调用两次getProperty
        verify(mockPropertyManager, times(2)).getProperty(anyInt(), anyInt());
    }

    @Test
    public void testGetCachedVin_NotCached() {
        vinProvider = new VinProvider(mockCar);
        assertNull(vinProvider.getCachedVin());
    }

    @Test
    public void testGetCachedVin_Cached() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(VALID_VIN);

        vinProvider = new VinProvider(mockCar);
        vinProvider.getVinCode();

        assertEquals(VALID_VIN, vinProvider.getCachedVin());
    }

    // ========== 静态方法测试 ==========

    @Test
    public void testGetRequiredLength() {
        assertEquals(17, VinProvider.getRequiredLength());
    }

    // ========== 边界条件测试 ==========

    @Test
    public void testGetVinCode_WithLeadingSpaces() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn("  " + VALID_VIN);  // 前导空格

        vinProvider = new VinProvider(mockCar);
        String vin = vinProvider.getVinCode();

        assertEquals(VALID_VIN, vin);  // 应去除空格
    }

    @Test
    public void testGetVinCode_WithTrailingSpaces() throws VinUnavailableException {
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(VALID_VIN + "  ");  // 后缀空格

        vinProvider = new VinProvider(mockCar);
        String vin = vinProvider.getVinCode();

        assertEquals(VALID_VIN, vin);  // 应去除空格
    }

    @Test
    public void testGetVinCode_AllNumeric() throws VinUnavailableException {
        String numericVin = "12345678901234567";  // 17位数字
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(numericVin);

        vinProvider = new VinProvider(mockCar);
        String vin = vinProvider.getVinCode();

        assertEquals(numericVin, vin);
    }

    @Test
    public void testGetVinCode_AllLetters() throws VinUnavailableException {
        String letterVin = "ABCDEFGHJKLMNPRST";  // 17位字母 (不含I/O/Q)
        when(mockPropertyManager.getProperty(anyInt(), anyInt())).thenReturn(mockPropertyValue);
        when(mockPropertyValue.getValue()).thenReturn(letterVin);

        vinProvider = new VinProvider(mockCar);
        String vin = vinProvider.getVinCode();

        assertEquals(letterVin, vin);
    }
}