# 哨兵模式预约设置界面使用指南

## 概述

本文档介绍哨兵模式预约设置界面的功能、使用方法和技术实现。

**完成日期**: 2026-01-02
**负责人**: ICC Team

---

## 功能特性

### 1. 核心功能

- **预约开关**: 启用/禁用哨兵模式预约
- **时间设置**: 配置开始时间和结束时间
- **循环模式**: 支持单次和每天重复
- **持久化存储**: 使用SharedPreferences保存设置
- **定时调度**: 集成AlarmManager实现精准触发

### 2. UI特性

- **深色主题**: GitHub风格设计，适合车载环境
- **直观操作**: 时间选择器，一键设置
- **实时反馈**: Toast提示操作结果
- **状态指示**: 开关状态清晰显示

---

## 使用方法

### 1. 打开设置界面

在主界面点击"⚙️ 哨兵模式预约设置"按钮

### 2. 配置预约

1. **启用预约**: 打开顶部开关
2. **设置开始时间**: 点击"开始时间"区域，选择预约开启时间（如晚上10:30）
3. **设置结束时间**: 点击"结束时间"区域，选择预约结束时间（如次日上午10:30）
4. **选择循环模式**:
   - **单次**: 仅执行一次
   - **每天**: 每天自动重复
5. **保存设置**: 点击"保存设置"按钮

### 3. 查看预约状态

- Toast提示会显示预约设置成功，以及下次触发时间
- 设置会自动保存到SharedPreferences

---

## 技术架构

### 架构图

```mermaid
graph TB
    subgraph UI层
        A[MainActivity] -->|点击设置按钮| B[SettingsActivity]
        B -->|用户操作| C[TimePickerDialog]
        B -->|保存| D[SharedPreferences]
    end

    subgraph 业务层
        D -->|加载配置| E[ScheduleManager]
        E -->|创建预约| F[ScheduleConfig]
        E -->|执行调度| G[ScheduleExecutor]
    end

    subgraph 系统层
        G -->|设置闹钟| H[AlarmManager]
        H -->|触发| I[ScheduleAlarmReceiver]
        I -->|发送事件| J[SentryStateMachine]
    end

    J -->|状态转换| K[SentryService]
    K -->|启动录制| L[VideoManager]
```

### 数据流

```mermaid
sequenceDiagram
    participant User
    participant SettingsActivity
    participant SharedPreferences
    participant ScheduleManager
    participant AlarmManager

    User->>SettingsActivity: 设置预约参数
    User->>SettingsActivity: 点击保存
    SettingsActivity->>SharedPreferences: 保存配置
    SettingsActivity->>ScheduleManager: addSchedule(config)
    ScheduleManager->>ScheduleManager: 检查冲突
    ScheduleManager->>ScheduleExecutor: scheduleAlarm(config)
    ScheduleExecutor->>AlarmManager: setExactAndAllowWhileIdle()
    AlarmManager-->>User: Toast提示成功
```

---

## 代码结构

### 文件清单

```
ui/
├── SettingsActivity.java          // 设置界面Activity (~290行)
└── MainActivity.java               // 主界面 (添加设置入口)

res/layout/
├── activity_settings.xml           // 设置界面布局
├── setting_item_background.xml     // 设置项背景
└── button_primary.xml              // 主按钮样式

AndroidManifest.xml                 // Activity注册
```

### 关键类

#### SettingsActivity.java

```java
public class SettingsActivity extends AppCompatActivity {
    // SharedPreferences键
    private static final String PREFS_NAME = "SentrySettings";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_START_HOUR = "start_hour";
    private static final String KEY_START_MINUTE = "start_minute";
    private static final String KEY_END_HOUR = "end_hour";
    private static final String KEY_END_MINUTE = "end_minute";
    private static final String KEY_REPEAT_MODE = "repeat_mode";

    // UI组件
    private SwitchCompat switchEnable;
    private TextView textStartTime;
    private TextView textEndTime;
    private RadioGroup radioGroupRepeat;

    // 核心方法
    private void saveSettings();        // 保存到SharedPreferences
    private void scheduleTask();        // 调度定时任务
    private void showTimePicker();      // 显示时间选择器
}
```

---

## 配置存储

### SharedPreferences结构

```xml
<SentrySettings>
    <boolean name="enabled" value="true" />
    <int name="start_hour" value="22" />
    <int name="start_minute" value="30" />
    <int name="end_hour" value="10" />
    <int name="end_minute" value="30" />
    <int name="repeat_mode" value="1" />  <!-- 0=单次, 1=每天 -->
</SentrySettings>
```

### ScheduleConfig映射

```java
// SharedPreferences → ScheduleConfig
ScheduleConfig config = new ScheduleConfig.Builder()
    .id("sentry_schedule_default")
    .startTime(startCalendar.getTimeInMillis())
    .endTime(endCalendar.getTimeInMillis())
    .repeatMode(repeatMode == 1
        ? ScheduleConfig.RepeatMode.DAILY
        : ScheduleConfig.RepeatMode.ONCE)
    .enabled(true)
    .description("哨兵模式预约")
    .build();
```

---

## 定时调度逻辑

### 时间计算

```java
// 1. 构建开始时间
Calendar startCalendar = Calendar.getInstance();
startCalendar.set(Calendar.HOUR_OF_DAY, startHour);
startCalendar.set(Calendar.MINUTE, startMinute);
startCalendar.set(Calendar.SECOND, 0);

// 2. 如果开始时间已过，则设置为明天
if (startCalendar.getTimeInMillis() <= System.currentTimeMillis()) {
    startCalendar.add(Calendar.DAY_OF_MONTH, 1);
}

// 3. 构建结束时间（自动判断是否次日）
Calendar endCalendar = Calendar.getInstance();
endCalendar.set(Calendar.HOUR_OF_DAY, endHour);
endCalendar.set(Calendar.MINUTE, endMinute);

if (endCalendar.getTimeInMillis() <= startCalendar.getTimeInMillis()) {
    endCalendar.add(Calendar.DAY_OF_MONTH, 1);
}
```

### 调度流程

```java
// 1. 添加或更新预约
ScheduleManager scheduleManager = ScheduleManager.getInstance(this);
ScheduleConfig existingConfig = scheduleManager.getSchedule("sentry_schedule_default");

if (existingConfig != null) {
    // 更新现有预约
    scheduleManager.updateSchedule(config);
} else {
    // 添加新预约
    scheduleManager.addSchedule(config);
}

// 2. ScheduleManager内部流程
// - 保存到ScheduleStorage
// - 调用ScheduleExecutor.scheduleAlarm()
// - 设置AlarmManager精准闹钟
```

---

## UI设计规范

### 颜色方案

```xml
<!-- 背景色 -->
<color name="background_primary">#0D1117</color>      <!-- 主背景 -->
<color name="background_secondary">#1C2128</color>    <!-- 卡片背景 -->
<color name="background_border">#2D333B</color>       <!-- 边框 -->

<!-- 文字色 -->
<color name="text_primary">#FFFFFF</color>            <!-- 主文字 -->
<color name="text_secondary">#8B949E</color>          <!-- 次要文字 -->
<color name="text_accent">#00D9B5</color>             <!-- 强调文字 -->

<!-- 强调色 -->
<color name="accent_primary">#00D9B5</color>          <!-- 主强调色（绿色） -->
<color name="accent_warning">#FFB400</color>          <!-- 警告色（橙色） -->
```

### 组件样式

**设置项卡片**:
- 背景: `#1C2128`
- 圆角: 8dp
- 边框: 1dp `#2D333B`
- 内边距: 12dp

**主按钮**:
- 背景: `#00D9B5`（正常）/ `#009978`（按下）
- 圆角: 8dp
- 高度: 56dp
- 文字: 18sp 白色

---

## 测试要点

### 功能测试

1. **时间设置**
   - [ ] 开始时间可正常选择
   - [ ] 结束时间可正常选择
   - [ ] 次日时间显示正确（如"次日 上午10:30"）

2. **循环模式**
   - [ ] 单次模式切换正常
   - [ ] 每天模式切换正常
   - [ ] 模式保存和加载正确

3. **预约调度**
   - [ ] 保存后Toast提示正确
   - [ ] AlarmManager闹钟设置成功
   - [ ] 关闭预约后闹钟取消

4. **数据持久化**
   - [ ] 退出后重新进入，配置保持
   - [ ] 应用重启后，配置保持
   - [ ] 系统重启后，预约恢复（BootCompletedReceiver）

### UI测试

1. **布局显示**
   - [ ] 深色主题渲染正常
   - [ ] 文字大小适配车载屏幕
   - [ ] 组件对齐和间距合理

2. **交互反馈**
   - [ ] 点击响应灵敏
   - [ ] Toast提示清晰
   - [ ] 开关状态可见

---

## 未来优化

### P1 优先级

- [ ] 添加预约通知（提前5分钟提醒）
- [ ] 状态实时同步到主界面
- [ ] 预约历史记录查看

### P2 优先级

- [ ] 支持多个预约配置
- [ ] 每周重复模式（选择周几）
- [ ] 工作日/周末快捷选项

### P3 优先级

- [ ] 预约冲突智能检测提示
- [ ] 一键清除所有预约
- [ ] 导入/导出预约配置

---

## 常见问题

### Q1: 如何取消预约？

A: 在设置界面关闭顶部开关，然后点击"保存设置"。系统会自动删除预约并取消AlarmManager闹钟。

### Q2: 预约时间已过怎么办？

A: 系统会自动计算下一次触发时间。如果是"单次"模式，会设置为明天同一时间；如果是"每天"模式，会设置为下一个匹配的时间。

### Q3: 系统重启后预约会丢失吗？

A: 不会。系统通过`BootCompletedReceiver`监听开机广播，会自动恢复所有预约并重新设置闹钟。

### Q4: 如何验证预约是否生效？

A: 检查以下几点：
1. Toast提示"预约已设置"
2. 查看Logcat日志 `ScheduleManager: Schedule added successfully`
3. 使用`adb shell dumpsys alarm`查看系统闹钟

---

## 相关文档

- [预约管理模块指南](SCHEDULE_MODULE_GUIDE.md)
- [功能清单](FEATURE_CHECKLIST.md)
- [状态机设计](../sentrymode/ARCHITECTURE_REFACTOR_DESIGN.md)

---

**文档维护**: 持续更新
**负责人**: ICC Team
**最后更新**: 2026-01-02
