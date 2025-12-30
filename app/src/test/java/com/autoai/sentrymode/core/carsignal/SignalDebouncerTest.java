package com.autoai.sentrymode.core.carsignal;

import android.os.Handler;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * SignalDebouncer 单元测试
 *
 * 测试场景:
 * 1. 基本去抖功能
 * 2. 信号抖动时取消前一次任务
 * 3. 立即执行功能
 * 4. 取消待执行任务
 *
 * @author ICC Team
 * @version 1.0
 */
public class SignalDebouncerTest {

    @Mock
    private Handler mockHandler;

    @Captor
    private ArgumentCaptor<Runnable> runnableCaptor;

    private SignalDebouncer debouncer;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        debouncer = new SignalDebouncer(mockHandler, 500);
    }

    @Test
    public void testDebounce_shouldPostDelayedTask() {
        // Arrange
        Runnable action = mock(Runnable.class);

        // Act
        debouncer.debounce("test_signal", action);

        // Assert
        verify(mockHandler).postDelayed(any(Runnable.class), eq(500L));
        assertTrue(debouncer.hasPending("test_signal"));
    }

    @Test
    public void testDebounce_shouldCancelPreviousTask() {
        // Arrange
        Runnable action1 = mock(Runnable.class);
        Runnable action2 = mock(Runnable.class);

        // Act
        debouncer.debounce("test_signal", action1);
        debouncer.debounce("test_signal", action2);

        // Assert
        // 应该有两次 postDelayed 调用
        verify(mockHandler, times(2)).postDelayed(any(Runnable.class), eq(500L));
        // 应该有一次 removeCallbacks 调用 (取消第一个任务)
        verify(mockHandler, times(1)).removeCallbacks(any(Runnable.class));
    }

    @Test
    public void testExecuteImmediately_shouldRunActionDirectly() {
        // Arrange
        Runnable action = mock(Runnable.class);

        // Act
        debouncer.executeImmediately("test_signal", action);

        // Assert
        verify(action).run();
        verify(mockHandler, never()).postDelayed(any(Runnable.class), anyLong());
        assertFalse(debouncer.hasPending("test_signal"));
    }

    @Test
    public void testCancelPending_shouldRemoveTask() {
        // Arrange
        Runnable action = mock(Runnable.class);
        debouncer.debounce("test_signal", action);

        // Act
        debouncer.cancelPending("test_signal");

        // Assert
        verify(mockHandler).removeCallbacks(any(Runnable.class));
        assertFalse(debouncer.hasPending("test_signal"));
    }

    @Test
    public void testCancelAll_shouldRemoveAllTasks() {
        // Arrange
        debouncer.debounce("signal1", mock(Runnable.class));
        debouncer.debounce("signal2", mock(Runnable.class));
        debouncer.debounce("signal3", mock(Runnable.class));

        // Act
        debouncer.cancelAll();

        // Assert
        verify(mockHandler, atLeast(3)).removeCallbacks(any(Runnable.class));
        assertFalse(debouncer.hasPending("signal1"));
        assertFalse(debouncer.hasPending("signal2"));
        assertFalse(debouncer.hasPending("signal3"));
    }
}