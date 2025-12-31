package com.autoai.sentrymode.core.network;

import com.autoai.sentrymode.core.network.config.Environment;
import com.autoai.sentrymode.core.network.config.NetworkConfig;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.*;

/**
 * NetworkConfig 单元测试
 */
@RunWith(RobolectricTestRunner.class)
public class NetworkConfigTest {

    private NetworkConfig config;

    @Before
    public void setUp() {
        config = NetworkConfig.getInstance();
    }

    @Test
    public void testEnvironmentEnum() {
        assertEquals(1, Environment.DEV.getCode());
        assertEquals(2, Environment.PRE.getCode());
        assertEquals(3, Environment.PROD.getCode());

        assertEquals(Environment.DEV, Environment.fromCode(1));
        assertEquals(Environment.PRE, Environment.fromCode(2));
        assertEquals(Environment.PROD, Environment.fromCode(3));
        assertEquals(Environment.PROD, Environment.fromCode(999)); // 默认生产
    }

    @Test
    public void testGetBaseUrl() {
        assertNotNull(config.getBaseUrl());
        assertTrue(config.getBaseUrl().startsWith("https://"));
    }

    @Test
    public void testGetApiUrl() {
        String eventUrl = config.getApiUrl(NetworkConfig.ENDPOINT_EVENT_UPLOAD);
        assertTrue(eventUrl.contains("/biz/v5/event/vehicleEvent"));

        String ossUrl = config.getApiUrl(NetworkConfig.ENDPOINT_OSS_TOKEN);
        assertTrue(ossUrl.contains("/biz/v5/authHub/token"));

        String streamUrl = config.getApiUrl(NetworkConfig.ENDPOINT_STREAM_CONTROL);
        assertTrue(streamUrl.contains("/biz/v5/stream/control"));
    }

    @Test
    public void testBuildOssObjectPath() {
        config.setVin("TEST_VIN_123");
        String localPath = "/storage/emulated/0/video.mp4";
        String ossPath = config.buildOssObjectPath(localPath);

        assertEquals("vehicle/TEST_VIN_123/storage/emulated/0/video.mp4", ossPath);
    }

    @Test
    public void testBuildOssUrl() {
        String objectPath = "vehicle/VIN123/test.mp4";
        String ossUrl = config.buildOssUrl(objectPath);

        assertEquals("https://bjmarket.oss-cn-hangzhou.aliyuncs.com/vehicle/VIN123/test.mp4",
                ossUrl);
    }

    @Test
    public void testConstants() {
        assertEquals(15000, NetworkConfig.CONNECT_TIMEOUT);
        assertEquals(30000, NetworkConfig.READ_TIMEOUT);
        assertEquals(3, NetworkConfig.MAX_RETRY_COUNT);
        assertEquals(10, NetworkConfig.UPLOAD_THREAD_COUNT);
        assertEquals(20 * 1024 * 1024, NetworkConfig.UPLOAD_PART_SIZE);
    }
}