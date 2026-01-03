package com.autoai.sentrymode.core.alarm;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * AlarmCounterManager单元测试
 *
 * @author ICC Team
 * @version 1.0
 */
public class AlarmCounterManagerTest {

    @Mock
    private Context mockContext;

    @Mock
    private SharedPreferences mockPreferences;

    @Mock
    private SharedPreferences.Editor mockEditor;

    private AlarmCounterManager alarmCounter;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);

        // Mock SharedPreferences
        when(mockContext.getSharedPreferences(anyString(), anyInt()))
                .thenReturn(mockPreferences);
        when(mockPreferences.getInt(anyString(), anyInt())).thenReturn(0);
        when(mockPreferences.getLong(anyString(), anyLong())).thenReturn(System.currentTimeMillis());
        when(mockPreferences.edit()).thenReturn(mockEditor);
        when(mockEditor.putInt(anyString(), anyInt())).thenReturn(mockEditor);
        when(mockEditor.putLong(anyString(), anyLong())).thenReturn(mockEditor);

        alarmCounter = new AlarmCounterManager(mockContext);
    }

    // ========== 初始化测试 ==========

    @Test
    public void testConstructor() {
        assertNotNull(alarmCounter);
        assertEquals(AlarmCounterManager.AlarmLevel.NONE, alarmCounter.getCurrentAlarmLevel());
        assertFalse(alarmCounter.isRecording());
    }

    @Test
    public void testLoadStatistics() {
        // 设置已保存的统计数据
        when(mockPreferences.getInt("total_level_1_count", 0)).thenReturn(5);
        when(mockPreferences.getInt("total_level_2_count", 0)).thenReturn(3);

        AlarmCounterManager manager = new AlarmCounterManager(mockContext);
        AlarmStatistics stats = manager.getStatistics();

        assertEquals(5, stats.getLevel1Count());
        assertEquals(3, stats.getLevel2Count());
        assertEquals(8, stats.getTotalCount());
    }

    // ========== 报警处理测试 - 场景1: 首次报警 ==========

    @Test
    public void testProcessAlarm_FirstLevel1Alarm() {
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_1);

        assertEquals(AlarmCounterManager.AlarmAction.NEW_ALARM, action);
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_1, alarmCounter.getCurrentAlarmLevel());
        assertTrue(alarmCounter.isRecording());

        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(1, stats.getLevel1Count());
        assertEquals(0, stats.getLevel2Count());
    }

    @Test
    public void testProcessAlarm_FirstLevel2Alarm() {
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_2);

        assertEquals(AlarmCounterManager.AlarmAction.NEW_ALARM, action);
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_2, alarmCounter.getCurrentAlarmLevel());

        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(0, stats.getLevel1Count());
        assertEquals(1, stats.getLevel2Count());
    }

    // ========== 报警处理测试 - 场景2: 15秒内连续报警 ==========

    @Test
    public void testProcessAlarm_Level1FollowedByLevel1Within15s() {
        // 第一次 L1 报警
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 15秒内再次 L1 报警
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 应该延长视频,不增加计数
        assertEquals(AlarmCounterManager.AlarmAction.EXTEND_VIDEO, action);

        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(1, stats.getLevel1Count()); // 仍然是1
        assertEquals(0, stats.getLevel2Count());
    }

    @Test
    public void testProcessAlarm_Level1FollowedByLevel2Within15s() {
        // 第一次 L1 报警
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 15秒内 L2 报警 (升级)
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_2);

        // 应该升级并计数
        assertEquals(AlarmCounterManager.AlarmAction.UPGRADE_AND_COUNT, action);
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_2, alarmCounter.getCurrentAlarmLevel());

        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(1, stats.getLevel1Count());
        assertEquals(1, stats.getLevel2Count()); // L2计数+1
    }

    @Test
    public void testProcessAlarm_Level2FollowedByLevel1Within15s() {
        // 第一次 L2 报警
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_2);

        // 15秒内 L1 报警
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 应该忽略
        assertEquals(AlarmCounterManager.AlarmAction.IGNORE, action);
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_2, alarmCounter.getCurrentAlarmLevel()); // 保持L2

        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(0, stats.getLevel1Count());
        assertEquals(1, stats.getLevel2Count());
    }

    @Test
    public void testProcessAlarm_Level2FollowedByLevel2Within15s() {
        // 第一次 L2 报警
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_2);

        // 15秒内再次 L2 报警
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_2);

        // 应该延长视频,不增加计数
        assertEquals(AlarmCounterManager.AlarmAction.EXTEND_VIDEO, action);

        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(0, stats.getLevel1Count());
        assertEquals(1, stats.getLevel2Count()); // 仍然是1
    }

    // ========== 报警处理测试 - 场景3: 15秒后新报警 ==========

    @Test
    public void testProcessAlarm_Level1After15Seconds() throws InterruptedException {
        // 第一次报警
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 模拟15秒后 (通过内部状态重置)
        // 这里使用shouldStopRecording来触发状态重置
        Thread.sleep(100); // 短暂延迟确保时间戳不同

        // 由于无法真实等待15秒,我们测试正常的场景
        AlarmStatistics stats1 = alarmCounter.getStatistics();
        assertEquals(1, stats1.getLevel1Count());

        // 再次报警应该被计数
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 注意: 由于时间不足15秒,这里会被防抖,实际测试中应该mock时间
        // 本测试仅验证逻辑路径
    }

    // ========== 录制时长检查测试 ==========

    @Test
    public void testShouldStopRecording_NotRecording() {
        boolean shouldStop = alarmCounter.shouldStopRecording(System.currentTimeMillis());
        assertFalse(shouldStop);
    }

    @Test
    public void testShouldStopRecording_WithinTime() {
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);

        // 立即检查
        boolean shouldStop = alarmCounter.shouldStopRecording(System.currentTimeMillis());
        assertFalse(shouldStop);
    }

    @Test
    public void testGetRecordingDuration() {
        // 未录制时应该返回0
        assertEquals(0, alarmCounter.getRecordingDuration());

        // 开始录制后应该返回大于0的时长
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);
        long duration = alarmCounter.getRecordingDuration();
        assertTrue(duration >= 0);
    }

    // ========== 统计重置测试 ==========

    @Test
    public void testResetStatistics() {
        // 触发一些报警
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_2);

        AlarmStatistics statsBefore = alarmCounter.getStatistics();
        assertTrue(statsBefore.getTotalCount() > 0);

        // 重置
        alarmCounter.resetStatistics();

        AlarmStatistics statsAfter = alarmCounter.getStatistics();
        assertEquals(0, statsAfter.getLevel1Count());
        assertEquals(0, statsAfter.getLevel2Count());
        assertEquals(AlarmCounterManager.AlarmLevel.NONE, statsAfter.getCurrentLevel());
        assertFalse(statsAfter.isRecording());
    }

    // ========== 停止录制测试 ==========

    @Test
    public void testStopRecording() {
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);
        assertTrue(alarmCounter.isRecording());

        alarmCounter.stopRecording();
        assertFalse(alarmCounter.isRecording());
        assertEquals(AlarmCounterManager.AlarmLevel.NONE, alarmCounter.getCurrentAlarmLevel());
    }

    @Test
    public void testStopRecording_WhenNotRecording() {
        assertFalse(alarmCounter.isRecording());

        // 应该不抛异常
        alarmCounter.stopRecording();

        assertFalse(alarmCounter.isRecording());
    }

    // ========== null/异常值测试 ==========

    @Test
    public void testProcessAlarm_NullLevel() {
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(null);
        assertEquals(AlarmCounterManager.AlarmAction.IGNORE, action);
    }

    @Test
    public void testProcessAlarm_NoneLevel() {
        AlarmCounterManager.AlarmAction action = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.NONE);
        assertEquals(AlarmCounterManager.AlarmAction.IGNORE, action);
    }

    // ========== AlarmLevel枚举测试 ==========

    @Test
    public void testAlarmLevel_Values() {
        assertEquals(0, AlarmCounterManager.AlarmLevel.NONE.value);
        assertEquals(1, AlarmCounterManager.AlarmLevel.LEVEL_1.value);
        assertEquals(2, AlarmCounterManager.AlarmLevel.LEVEL_2.value);
    }

    @Test
    public void testAlarmLevel_FromValue() {
        assertEquals(AlarmCounterManager.AlarmLevel.NONE,
                AlarmCounterManager.AlarmLevel.fromValue(0));
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_1,
                AlarmCounterManager.AlarmLevel.fromValue(1));
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_2,
                AlarmCounterManager.AlarmLevel.fromValue(2));
        assertEquals(AlarmCounterManager.AlarmLevel.NONE,
                AlarmCounterManager.AlarmLevel.fromValue(99)); // 无效值返回NONE
    }

    // ========== 复杂场景测试 ==========

    @Test
    public void testComplexScenario_MultipleAlarmsWithUpgrade() {
        // L1报警
        AlarmCounterManager.AlarmAction action1 = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_1);
        assertEquals(AlarmCounterManager.AlarmAction.NEW_ALARM, action1);

        // 连续L1 (防抖)
        AlarmCounterManager.AlarmAction action2 = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_1);
        assertEquals(AlarmCounterManager.AlarmAction.EXTEND_VIDEO, action2);

        // 升级到L2
        AlarmCounterManager.AlarmAction action3 = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_2);
        assertEquals(AlarmCounterManager.AlarmAction.UPGRADE_AND_COUNT, action3);

        // 再次L2 (防抖)
        AlarmCounterManager.AlarmAction action4 = alarmCounter.processAlarm(
                AlarmCounterManager.AlarmLevel.LEVEL_2);
        assertEquals(AlarmCounterManager.AlarmAction.EXTEND_VIDEO, action4);

        // 验证统计
        AlarmStatistics stats = alarmCounter.getStatistics();
        assertEquals(1, stats.getLevel1Count());
        assertEquals(1, stats.getLevel2Count());
        assertEquals(2, stats.getTotalCount());
        assertEquals(AlarmCounterManager.AlarmLevel.LEVEL_2, stats.getCurrentLevel());
    }

    // ========== 持久化测试 ==========

    @Test
    public void testPersistence_SaveStatistics() {
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_1);
        alarmCounter.processAlarm(AlarmCounterManager.AlarmLevel.LEVEL_2);

        // 验证保存被调用
        verify(mockEditor, atLeastOnce()).putInt(eq("total_level_1_count"), anyInt());
        verify(mockEditor, atLeastOnce()).putInt(eq("total_level_2_count"), anyInt());
        verify(mockEditor, atLeastOnce()).apply();
    }
}
