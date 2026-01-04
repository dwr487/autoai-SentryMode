# 预约管理模块开发文档

## 概述

预约管理模块 (Schedule Module) 实现了哨兵模式的定时触发功能,支持单次和周期性预约。

## 模块架构

```mermaid
graph TD
    A[ScheduleManager] -->|管理| B[ScheduleConfig]
    A -->|持久化| C[ScheduleStorage]
    A -->|调度| D[ScheduleExecutor]
    D -->|AlarmManager| E[系统闹钟]
    E -->|触发| F[ScheduleAlarmReceiver]
    F -->|启动| G[SentryService]
    G -->|发送事件| H[ScheduleTriggeredEvent]
    H -->|状态机| I[SentryStateMachine]

    J[BootCompletedReceiver] -->|恢复| A

    style A fill:#90EE90
    style D fill:#FFD700
    style I fill:#87CEEB
```

## 核心组件

### 1. ScheduleConfig (预约配置)

**位置**: `app/src/main/java/com/autoai/sentrymode/core/schedule/ScheduleConfig.java`

**功能**:
- 定义预约规则 (时间、周期、描述)
- 支持5种重复模式
- 计算下次触发时间
- 时间范围检查

**重复模式**:
```java
public enum RepeatMode {
    ONCE,       // 单次
    DAILY,      // 每天
    WEEKLY,     // 每周
    WORKDAY,    // 工作日 (周一到周五)
    WEEKEND     // 周末 (周六周日)
}
```

**使用示例**:
```java
// 单次预约: 明天早上8点
Calendar cal = Calendar.getInstance();
cal.add(Calendar.DAY_OF_YEAR, 1);
cal.set(Calendar.HOUR_OF_DAY, 8);
cal.set(Calendar.MINUTE, 0);

ScheduleConfig config = new ScheduleConfig.Builder()
    .startTime(cal.getTimeInMillis())
    .repeatMode(ScheduleConfig.RepeatMode.ONCE)
    .description("明天早上8点启动")
    .build();

// 每天重复: 每天早上7点
ScheduleConfig dailyConfig = new ScheduleConfig.Builder()
    .startTime(getTimeOfDay(7, 0))  // 今天7:00
    .repeatMode(ScheduleConfig.RepeatMode.DAILY)
    .description("每天早上7点启动")
    .build();

// 每周重复: 周一、周三、周五早上8点
ScheduleConfig weeklyConfig = new ScheduleConfig.Builder()
    .startTime(getTimeOfDay(8, 0))
    .repeatMode(ScheduleConfig.RepeatMode.WEEKLY)
    .weekDays(Calendar.MONDAY, Calendar.WEDNESDAY, Calendar.FRIDAY)
    .description("周一三五早上8点启动")
    .build();
```

### 2. ScheduleStorage (预约持久化)

**位置**: `app/src/main/java/com/autoai/sentrymode/core/schedule/ScheduleStorage.java`

**功能**:
- 使用SharedPreferences存储预约列表
- JSON序列化/反序列化
- 线程安全 (synchronized)
- CRUD操作

**存储格式**:
```json
{
  "schedules": [
    {
      "id": "schedule_1234567890",
      "startTime": 1704009600000,
      "endTime": 0,
      "repeatMode": 1,
      "enabled": true,
      "description": "每天早上7点",
      "weekDays": [false, false, false, false, false, false, false]
    }
  ]
}
```

### 3. ScheduleExecutor (预约执行器)

**位置**: `app/src/main/java/com/autoai/sentrymode/core/schedule/ScheduleExecutor.java`

**功能**:
- 设置系统闹钟 (AlarmManager)
- 取消闹钟
- 接收闹钟广播
- 触发哨兵模式

**AlarmManager策略**:
```java
// Android 6.0+ (支持Doze模式)
alarmManager.setExactAndAllowWhileIdle(
    AlarmManager.RTC_WAKEUP,
    triggerTime,
    pendingIntent
);

// Android 4.4-5.1
alarmManager.setExact(
    AlarmManager.RTC_WAKEUP,
    triggerTime,
    pendingIntent
);
```

### 4. ScheduleManager (预约管理器)

**位置**: `app/src/main/java/com/autoai/sentrymode/core/schedule/ScheduleManager.java`

**功能**:
- 统一管理所有预约
- 添加/删除/更新预约
- 启用/禁用预约
- 预约冲突检测
- 监听器通知

**API示例**:
```java
ScheduleManager manager = ScheduleManager.getInstance(context);

// 添加预约
manager.addSchedule(config);

// 更新预约
manager.updateSchedule(updatedConfig);

// 删除预约
manager.deleteSchedule("schedule_id");

// 启用/禁用
manager.enableSchedule("schedule_id");
manager.disableSchedule("schedule_id");

// 获取所有预约
List<ScheduleConfig> schedules = manager.getAllSchedules();

// 同步所有预约 (系统重启后)
manager.syncAllSchedules();
```

### 5. BootCompletedReceiver (重启监听器)

**位置**: `app/src/main/java/com/autoai/sentrymode/core/schedule/BootCompletedReceiver.java`

**功能**:
- 监听系统重启事件
- 自动恢复所有预约到AlarmManager

### 6. ScheduleTriggeredEvent (预约触发事件)

**位置**: `app/src/main/java/com/autoai/sentrymode/core/statemachine/events/ScheduleTriggeredEvent.java`

**功能**:
- 预约触发时发送到状态机
- 携带预约配置信息

## 权限配置

### AndroidManifest.xml

```xml
<!-- 预约管理权限 -->
<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
<uses-permission android:name="android.permission.USE_EXACT_ALARM" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />

<!-- 预约闹钟广播 -->
<receiver
    android:name=".core.schedule.ScheduleExecutor$ScheduleAlarmReceiver"
    android:enabled="true"
    android:exported="false">
    <intent-filter>
        <action android:name="com.autoai.sentrymode.ACTION_SCHEDULE_TRIGGER" />
    </intent-filter>
</receiver>

<!-- 系统重启监听 -->
<receiver
    android:name=".core.schedule.BootCompletedReceiver"
    android:enabled="true"
    android:exported="true"
    android:permission="android.permission.RECEIVE_BOOT_COMPLETED">
    <intent-filter>
        <action android:name="android.intent.action.BOOT_COMPLETED" />
        <action android:name="android.intent.action.QUICKBOOT_POWERON" />
        <category android:name="android.intent.category.DEFAULT" />
    </intent-filter>
</receiver>
```

## 使用场景

### 场景1: 每天定时启动哨兵模式

```java
// 每天晚上10点启动哨兵模式
Calendar cal = Calendar.getInstance();
cal.set(Calendar.HOUR_OF_DAY, 22);
cal.set(Calendar.MINUTE, 0);
cal.set(Calendar.SECOND, 0);

ScheduleConfig config = new ScheduleConfig.Builder()
    .startTime(cal.getTimeInMillis())
    .repeatMode(ScheduleConfig.RepeatMode.DAILY)
    .description("每天晚上10点启动")
    .build();

ScheduleManager.getInstance(context).addSchedule(config);
```

### 场景2: 工作日定时启动

```java
// 工作日早上8点启动 (周一到周五)
Calendar cal = Calendar.getInstance();
cal.set(Calendar.HOUR_OF_DAY, 8);
cal.set(Calendar.MINUTE, 0);

ScheduleConfig config = new ScheduleConfig.Builder()
    .startTime(cal.getTimeInMillis())
    .repeatMode(ScheduleConfig.RepeatMode.WORKDAY)
    .description("工作日早上8点启动")
    .build();

ScheduleManager.getInstance(context).addSchedule(config);
```

### 场景3: 自定义周重复

```java
// 周二、周四、周六晚上9点
Calendar cal = Calendar.getInstance();
cal.set(Calendar.HOUR_OF_DAY, 21);
cal.set(Calendar.MINUTE, 0);

ScheduleConfig config = new ScheduleConfig.Builder()
    .startTime(cal.getTimeInMillis())
    .repeatMode(ScheduleConfig.RepeatMode.WEEKLY)
    .weekDays(Calendar.TUESDAY, Calendar.THURSDAY, Calendar.SATURDAY)
    .description("周二四六晚上9点启动")
    .build();

ScheduleManager.getInstance(context).addSchedule(config);
```

### 场景4: 监听预约事件

```java
ScheduleManager manager = ScheduleManager.getInstance(context);

manager.addListener(new ScheduleManager.ScheduleListener() {
    @Override
    public void onScheduleAdded(ScheduleConfig config) {
        Log.i(TAG, "预约已添加: " + config.getDescription());
    }

    @Override
    public void onScheduleUpdated(ScheduleConfig config) {
        Log.i(TAG, "预约已更新: " + config.getDescription());
    }

    @Override
    public void onScheduleDeleted(String scheduleId) {
        Log.i(TAG, "预约已删除: " + scheduleId);
    }

    @Override
    public void onScheduleTriggered(String scheduleId) {
        Log.i(TAG, "预约已触发: " + scheduleId);
    }
});
```

## 技术细节

### 时间计算

**getNextTriggerTime()** 算法:
1. 单次预约: 返回开始时间 (如果未过期)
2. 周期预约: 从当前时间开始,查找接下来30天内的第一个触发时间
3. 考虑结束时间限制

**shouldTrigger()** 检查:
1. 检查是否在时间范围内
2. 根据重复模式匹配日期
3. 匹配时分 (忽略秒)

### 冲突检测

简化版本: 如果两个预约的下次触发时间差小于10分钟,则认为冲突。

更严格的检测可以:
- 检查所有未来触发时间
- 考虑预约持续时间
- 检查时间范围重叠

### 持久化策略

使用SharedPreferences而非数据库的原因:
- 预约数量通常较少 (<100条)
- 读写频率低
- JSON序列化简单
- 无需复杂查询

## 测试方法

### 手动测试

```bash
# 1. 安装APK
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 2. 查看预约日志
adb logcat | grep -E "Schedule|Alarm"

# 3. 模拟系统重启
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED

# 4. 查看闹钟设置
adb shell dumpsys alarm | grep com.autoai.sentrymode
```

### 单元测试

```bash
./gradlew test
```

## 性能优化

### 电量优化
- 使用 `setExactAndAllowWhileIdle()` 支持Doze模式
- 避免频繁更新闹钟
- 批量设置多个预约

### 准确性优化
- 使用 `RTC_WAKEUP` 确保设备唤醒
- 精确触发时间 (不使用不精确API)

## 已知限制

1. **Android 12+ 精确闹钟限制**:
   - 需要用户授权 `SCHEDULE_EXACT_ALARM` 权限
   - 可以引导用户到设置页面

2. **Doze模式**:
   - 即使使用 `setExactAndAllowWhileIdle()`, 频繁触发会受限
   - 建议预约间隔 >= 15分钟

3. **冲突检测简化**:
   - 当前只检查下次触发时间
   - 未考虑持续时间

4. **最大30天查找**:
   - `getNextTriggerTime()` 只查找30天内
   - 特殊周重复可能超出范围

## 文件结构

```
app/src/main/java/com/autoai/sentrymode/core/schedule/
├── ScheduleConfig.java                    // 预约配置 (350行)
├── ScheduleStorage.java                   // 持久化存储 (230行)
├── ScheduleExecutor.java                  // 闹钟执行器 (180行)
├── ScheduleManager.java                   // 管理器 (380行)
└── BootCompletedReceiver.java             // 重启监听 (35行)

app/src/main/java/com/autoai/sentrymode/core/statemachine/events/
└── ScheduleTriggeredEvent.java            // 触发事件 (55行)
```

## 待办事项

- [ ] 添加预约UI界面 (ScheduleFragment)
- [ ] 实现预约通知 (触发前5分钟提醒)
- [ ] 完善冲突检测逻辑
- [ ] 添加预约历史记录
- [ ] 支持预约优先级

## 编译状态

✅ 编译成功 (BUILD SUCCESSFUL)
✅ 无编译错误
✅ AndroidManifest配置完成
✅ 核心功能代码完成

---

**开发时间**: 2025-12-31
**作者**: ICC Team
**版本**: v1.0.0
