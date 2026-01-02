# ScheduleTriggeredEvent 状态机集成文档

## 概述

本文档记录ScheduleTriggeredEvent（预约触发事件）与状态机的集成过程，实现预约自动启动哨兵模式的功能。

**实现日期**: 2026-01-02
**负责人**: ICC Team

---

## 集成内容

### 1. 状态机修改

#### 1.1 SentryStateMachine.java

**修改位置**: `reducer()` 方法，INACTIVE状态分支

**修改内容**:
```java
case INACTIVE:
    if (event instanceof ArmedEvent || event instanceof UserStartEvent) {
        // 锁车设防或用户手动开启 → 进入预开启状态
        return SentryState.PRE_ARMED;
    } else if (event instanceof ScheduleTriggeredEvent) {
        // 预约时间触发 → 直接激活（跳过预开启状态）
        Logger.i(TAG, "Schedule triggered, activating sentry mode");
        return SentryState.ACTIVE;
    }
    break;
```

**设计理由**:
- 预约触发时，车辆通常已经处于静止状态，无需60秒延时
- 直接从INACTIVE → ACTIVE，跳过PRE_ARMED状态
- 由副作用执行器（SentrySideEffectExecutor）处理启动逻辑

---

### 2. SentryService修改

#### 2.1 添加CMD_SCHEDULE命令

**修改文件**: `SentryService.java`

**新增常量**:
```java
public static final String EXTRA_SCHEDULE_ID = "schedule_id";
public static final int CMD_SCHEDULE = 3;  // 预约触发命令
```

**新增命令处理**:
```java
case CMD_SCHEDULE:
    String scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID);
    Logger.i(TAG, "Schedule triggered: " + scheduleId);
    stateMachine.handleEvent(new ScheduleTriggeredEvent(scheduleId));
    break;
```

**设计理由**:
- 使用独立的CMD_SCHEDULE命令区分预约触发和用户手动启动
- 传递schedule_id便于日志追踪和后续扩展

---

### 3. ScheduleExecutor修改

#### 3.1 修改startSentryMode()方法

**修改文件**: `ScheduleExecutor.ScheduleAlarmReceiver`

**修改前**:
```java
private void startSentryMode(Context context, ScheduleConfig config) {
    Intent serviceIntent = new Intent(context, SentryService.class);
    serviceIntent.putExtra(SentryService.EXTRA_COMMAND, SentryService.CMD_START);
    serviceIntent.putExtra(SentryService.EXTRA_SOURCE, SentryService.SOURCE_REMOTE);
    serviceIntent.putExtra("schedule_id", config.getId());
    // ...
}
```

**修改后**:
```java
private void startSentryMode(Context context, ScheduleConfig config) {
    Intent serviceIntent = new Intent(context, SentryService.class);
    serviceIntent.putExtra(SentryService.EXTRA_COMMAND, SentryService.CMD_SCHEDULE);
    serviceIntent.putExtra(SentryService.EXTRA_SCHEDULE_ID, config.getId());
    // ...
}
```

**设计理由**:
- 使用CMD_SCHEDULE而非CMD_START，明确触发来源
- 移除EXTRA_SOURCE参数，因为预约触发不区分本地/远程

---

## 数据流

### 完整触发流程

```mermaid
sequenceDiagram
    participant User
    participant SettingsActivity
    participant ScheduleManager
    participant AlarmManager
    participant ScheduleAlarmReceiver
    participant SentryService
    participant StateMachine
    participant SideEffectExecutor

    User->>SettingsActivity: 设置预约
    SettingsActivity->>ScheduleManager: addSchedule(config)
    ScheduleManager->>AlarmManager: setExactAndAllowWhileIdle()

    Note over AlarmManager: 等待触发时间...

    AlarmManager->>ScheduleAlarmReceiver: onReceive()
    ScheduleAlarmReceiver->>ScheduleAlarmReceiver: loadConfig()
    ScheduleAlarmReceiver->>SentryService: startService(CMD_SCHEDULE)
    SentryService->>StateMachine: handleEvent(ScheduleTriggeredEvent)
    StateMachine->>StateMachine: INACTIVE → ACTIVE
    StateMachine->>SideEffectExecutor: onEnterState(ACTIVE)
    SideEffectExecutor->>User: 启动录制/警告界面
```

### 状态转换图

```
[INACTIVE] --ScheduleTriggeredEvent--> [ACTIVE]
```

**说明**:
- 预约触发时，当前状态必须是INACTIVE
- 如果当前状态不是INACTIVE（例如已经处于ACTIVE），则事件被忽略
- 转换到ACTIVE后，SideEffectExecutor执行启动逻辑

---

## 事件流对比

### 用户手动启动 vs 预约触发

| 特性 | 用户手动启动 | 预约触发 |
|------|-------------|---------|
| Intent命令 | CMD_START | CMD_SCHEDULE |
| 触发事件 | UserStartEvent | ScheduleTriggeredEvent |
| 状态转换 | INACTIVE → PRE_ARMED → ACTIVE | INACTIVE → ACTIVE |
| 延时 | 60秒 | 无延时 |
| 来源标识 | LOCAL/REMOTE | SCHEDULER |

---

## 副作用处理

### SentrySideEffectExecutor

**触发时机**: 状态转换到ACTIVE时

**需要执行的副作用**:
1. ✅ 启动VideoManager录制
2. ✅ 显示WarningActivity
3. ✅ 上报事件到云端
4. ⏳ 启动算法监控（待集成）

**示例实现**:
```java
@Override
public void onEnterState(SentryState newState, SentryEvent event) {
    switch (newState) {
        case ACTIVE:
            Logger.i(TAG, "Entering ACTIVE state");

            // 启动录制
            videoManager.startRecording();

            // 显示警告界面（低风险）
            int riskLevel = determineRiskLevel(event);
            showWarningActivity(riskLevel);

            // 上报事件
            if (event instanceof ScheduleTriggeredEvent) {
                ScheduleTriggeredEvent ste = (ScheduleTriggeredEvent) event;
                reportScheduleTriggered(ste.getScheduleId());
            }
            break;
    }
}

private int determineRiskLevel(SentryEvent event) {
    if (event instanceof RiskDetectedEvent) {
        return WarningActivity.RISK_LEVEL_HIGH;
    }
    return WarningActivity.RISK_LEVEL_LOW;
}
```

---

## 测试验证

### 测试场景

#### 1. 正常预约触发

**步骤**:
1. 在SettingsActivity设置预约（例如：2分钟后）
2. 保存设置
3. 等待预约时间到达
4. 验证AlarmManager触发

**预期结果**:
- ✅ ScheduleAlarmReceiver接收到广播
- ✅ SentryService启动并处理CMD_SCHEDULE
- ✅ StateMachine状态: INACTIVE → ACTIVE
- ✅ WarningActivity显示（低风险粉色主题）
- ✅ 录制启动

#### 2. 预约冲突处理

**步骤**:
1. 设置预约A（10:00-11:00）
2. 设置预约B（10:30-11:30）
3. 保存

**预期结果**:
- ⚠️ ScheduleManager检测到冲突
- ⚠️ 预约B被拒绝或覆盖预约A

#### 3. 系统重启恢复

**步骤**:
1. 设置每天重复预约
2. 重启系统
3. 验证预约是否恢复

**预期结果**:
- ✅ BootCompletedReceiver接收到开机广播
- ✅ ScheduleManager.syncAllSchedules()重新设置闹钟
- ✅ 预约正常触发

### 日志验证

**关键日志**:
```
ScheduleAlarmReceiver: Received schedule trigger: sentry_schedule_default
ScheduleAlarmReceiver: Triggering Sentry Mode from schedule: 哨兵模式预约
SentryService: Handle command: 3, source: 1
SentryService: Schedule triggered: sentry_schedule_default
SentryStateMachine: Schedule triggered, activating sentry mode
SentryStateMachine: State Transition: INACTIVE → ACTIVE, Event: ScheduleTriggered
```

---

## 边界情况处理

### 1. 预约时状态非INACTIVE

**场景**: 预约触发时，哨兵模式已经处于ACTIVE状态

**处理逻辑**:
- StateMachine.reducer()忽略ScheduleTriggeredEvent
- 状态保持ACTIVE
- 日志记录但不执行操作

### 2. ScheduleConfig不存在

**场景**: AlarmManager触发但ScheduleConfig已被删除

**处理逻辑**:
```java
ScheduleConfig config = storage.getSchedule(scheduleId);
if (config == null) {
    Logger.e(TAG, "Schedule not found: " + scheduleId);
    return;  // 直接返回，不启动服务
}
```

### 3. 预约已禁用

**场景**: AlarmManager触发但ScheduleConfig.enabled = false

**处理逻辑**:
```java
if (!config.isEnabled()) {
    Logger.w(TAG, "Schedule is disabled: " + scheduleId);
    return;  // 直接返回
}
```

---

## 性能优化

### 1. 避免重复启动

**问题**: 周期性预约可能在短时间内重复触发

**优化方案**:
- ScheduleAlarmReceiver在触发后检查当前状态
- 如果已经ACTIVE，跳过启动

### 2. 快速响应

**问题**: AlarmManager触发到服务启动的延迟

**优化方案**:
- 使用setExactAndAllowWhileIdle()确保精准触发
- SentryService使用WorkerThread处理，避免主线程阻塞

---

## 后续扩展

### P1 优先级

- [ ] 添加预约结束逻辑（自动停止）
- [ ] 支持预约条件检查（例如：只在家时触发）
- [ ] 预约触发通知（提前5分钟提醒）

### P2 优先级

- [ ] 预约历史记录
- [ ] 预约统计（触发次数/成功率）
- [ ] 预约冲突智能合并

---

## 相关文档

- [预约管理模块指南](SCHEDULE_MODULE_GUIDE.md)
- [状态机设计](../sentrymode/ARCHITECTURE_REFACTOR_DESIGN.md)
- [功能清单](FEATURE_CHECKLIST.md)

---

**文档版本**: 1.0
**最后更新**: 2026-01-02
**负责人**: ICC Team
