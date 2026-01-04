package com.autoai.sentrymode.core.statemachine;

import com.autoai.sentrymode.core.statemachine.events.*;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 * P档监控功能集成测试
 * <p>
 * 验证档位变化事件对状态机的影响
 *
 * @author ICC Team
 * @version 1.0
 */
public class GearMonitoringTest {

    private SentryStateMachine stateMachine;
    private TestSideEffectExecutor sideEffectExecutor;

    @Before
    public void setUp() {
        sideEffectExecutor = new TestSideEffectExecutor();
        stateMachine = new SentryStateMachine(sideEffectExecutor);
    }

    // ========== 基础档位事件测试 ==========

    @Test
    public void testGearEvent_InactiveState_Ignored() {
        // INIT → INACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());

        // 非P档事件在 INACTIVE 状态下应被忽略
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_PreArmedState_NonPGear_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        assertEquals(SentryState.PRE_ARMED, stateMachine.getCurrentState());

        // 非P档 → 强制退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_ActiveState_NonPGear_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // 非P档 → 强制退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_PausedState_NonPGear_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE → PAUSED
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        stateMachine.handleEvent(new DisarmedEvent(false)); // 解防但未点火
        assertEquals(SentryState.PAUSED, stateMachine.getCurrentState());

        // 非P档 → 强制退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    // ========== P档事件测试 (不应触发退出) ==========

    @Test
    public void testGearEvent_PreArmedState_PGear_NoChange() {
        // INIT → INACTIVE → PRE_ARMED
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        assertEquals(SentryState.PRE_ARMED, stateMachine.getCurrentState());

        // P档事件 → 状态不变
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_PARK));
        assertEquals(SentryState.PRE_ARMED, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_ActiveState_PGear_NoChange() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // P档事件 → 状态不变
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_PARK));
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());
    }

    // ========== 各种非P档位测试 ==========

    @Test
    public void testGearEvent_ActiveState_DriveGear_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // D档 → 强制退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_ActiveState_ReverseGear_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // R档 → 强制退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_REVERSE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_ActiveState_NeutralGear_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // N档 → 强制退出 (虽然N档也不是行驶档,但为安全起见仍然退出)
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_NEUTRAL));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_ActiveState_ManualGear1_ExitsToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // 1档 → 强制退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_1));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    // ========== 档位变化序列测试 ==========

    @Test
    public void testGearEvent_Sequence_PToDToP() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // P → D (触发退出)
        stateMachine.handleEvent(new GearChangedEvent(
                GearChangedEvent.GEAR_DRIVE,
                GearChangedEvent.GEAR_PARK));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());

        // D → P (已经在 INACTIVE,不会再次改变)
        stateMachine.handleEvent(new GearChangedEvent(
                GearChangedEvent.GEAR_PARK,
                GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_Sequence_MultipleNonPGears() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // P → R
        stateMachine.handleEvent(new GearChangedEvent(
                GearChangedEvent.GEAR_REVERSE,
                GearChangedEvent.GEAR_PARK));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());

        // 已经退出,后续档位变化不影响状态
        stateMachine.handleEvent(new GearChangedEvent(
                GearChangedEvent.GEAR_DRIVE,
                GearChangedEvent.GEAR_REVERSE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    // ========== 与其他事件的优先级测试 ==========

    @Test
    public void testGearEvent_PriorityOverNormalEvents() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // 档位事件优先于其他非异常事件
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_AfterSystemFault_BothLeadToInactive() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // SystemFault 先触发
        stateMachine.handleEvent(new SystemFaultEvent(
                SystemFaultEvent.FaultType.SOC_LOW,
                "Low battery"));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());

        // 后续档位变化不会改变已经是 INACTIVE 的状态
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    // ========== 边界条件测试 ==========

    @Test
    public void testGearEvent_NullPreviousGear() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // 仅提供当前档位,无之前档位信息
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    @Test
    public void testGearEvent_PreArmedTimeout_ThenGearChange() {
        // INIT → INACTIVE → PRE_ARMED
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        assertEquals(SentryState.PRE_ARMED, stateMachine.getCurrentState());

        // 60s 延时到期前检测到非P档
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());

        // PreArmedTimeout 事件到达时,已经在 INACTIVE,不会改变状态
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());
    }

    // ========== 状态恢复测试 ==========

    @Test
    public void testGearEvent_ExitAndRestart() {
        // INIT → INACTIVE → PRE_ARMED → ACTIVE
        stateMachine.handleEvent(new InitDoneEvent());
        stateMachine.handleEvent(new ArmedEvent());
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());

        // 非P档触发退出
        stateMachine.handleEvent(new GearChangedEvent(GearChangedEvent.GEAR_DRIVE));
        assertEquals(SentryState.INACTIVE, stateMachine.getCurrentState());

        // 重新设防 (模拟挂回P档后重新锁车)
        stateMachine.handleEvent(new ArmedEvent());
        assertEquals(SentryState.PRE_ARMED, stateMachine.getCurrentState());

        // 正常激活
        stateMachine.handleEvent(new PreArmedTimeoutEvent());
        assertEquals(SentryState.ACTIVE, stateMachine.getCurrentState());
    }

    // ========== 测试用副作用执行器 ==========

    private static class TestSideEffectExecutor extends SideEffectExecutor {
        private int enterCount = 0;
        private int exitCount = 0;

        public TestSideEffectExecutor() {
            super(null, null);
        }

        @Override
        protected void handleEnterInit() {
            enterCount++;
        }

        @Override
        protected void handleEnterInactive() {
            enterCount++;
        }

        @Override
        protected void handleEnterPreArmed() {
            enterCount++;
        }

        @Override
        protected void handleEnterActive(SentryEvent triggerEvent) {
            enterCount++;
        }

        @Override
        protected void handleEnterPaused() {
            enterCount++;
        }

        @Override
        protected void handleExitActive() {
            exitCount++;
        }

        @Override
        protected void handleExitPaused(SentryState toState) {
            exitCount++;
        }

        public int getEnterCount() {
            return enterCount;
        }

        public int getExitCount() {
            return exitCount;
        }
    }
}
