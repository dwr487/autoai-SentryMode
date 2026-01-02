# 哨兵模式警告界面使用指南

## 概述

哨兵模式警告界面用于在车机检测到风险事件时，通过全屏黑屏显示动态警告信息，提醒用户车辆正在监控或发生异常情况。

**实现日期**: 2026-01-02
**负责人**: ICC Team

---

## 功能特性

### 1. 双重风险等级显示

#### 1.1 低风险警示（粉色主题）
- **颜色**: 粉色 (#FF69B4)
- **场景**: 哨兵模式已激活，正在常规监控
- **文字**: "哨兵模式已激活" / "正在监控中"
- **动画**: 缓慢脉动（1500ms周期）

#### 1.2 高风险警报（红色主题）
- **颜色**: 红色 (#FF0000)
- **场景**: 检测到高风险情况（入侵/碰撞/异响）
- **文字**: "检测到高风险情况" / "请注意"
- **动画**: 快速脉动（800ms周期）

### 2. UI元素

- **脉动圆圈**: 三层同心圆（外/中/内圈），模拟雷达扫描效果
- **中心图标**: 警告图标（感叹号）
- **状态文本**: 标题 + 描述信息
- **时间显示**: 右上角实时时间（HH:mm格式）

### 3. 系统行为

- **全屏显示**: 隐藏状态栏和导航栏
- **屏幕常亮**: 防止自动息屏
- **禁用返回键**: 防止误操作退出
- **横屏模式**: 适配车载屏幕
- **单例模式**: 使用singleTask launchMode

---

## 使用方法

### 1. 启动低风险警示

```java
Intent intent = new Intent(context, WarningActivity.class);
intent.putExtra(WarningActivity.EXTRA_RISK_LEVEL, WarningActivity.RISK_LEVEL_LOW);
intent.putExtra(WarningActivity.EXTRA_MESSAGE, "自定义消息");  // 可选
startActivity(intent);
```

### 2. 启动高风险警报

```java
Intent intent = new Intent(context, WarningActivity.class);
intent.putExtra(WarningActivity.EXTRA_RISK_LEVEL, WarningActivity.RISK_LEVEL_HIGH);
intent.putExtra(WarningActivity.EXTRA_MESSAGE, "检测到入侵");  // 可选
startActivity(intent);
```

### 3. 关闭警告界面

```java
// 在WarningActivity内部
finish();

// 或从外部发送广播/事件触发
```

---

## 技术实现

### 架构设计

```mermaid
graph TB
    A[RiskDetectedEvent] -->|风险检测| B[SentryStateMachine]
    B -->|状态转换| C[ACTIVE]
    C -->|启动警告| D[WarningActivity]
    D -->|显示UI| E[脉动动画]
    D -->|更新时间| F[TimeHandler]

    D -->|Intent Extra| G{风险等级}
    G -->|LOW| H[粉色主题]
    G -->|HIGH| I[红色主题]
```

### 脉动动画实现

#### 动画原理

使用ObjectAnimator实现三层圆圈的缩放和透明度变化：

```java
// 外圈动画
ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 1.0f, 1.2f);
ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 1.0f, 1.2f);
ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 0.8f, 0.3f);

// 组合动画
AnimatorSet animatorSet = new AnimatorSet();
animatorSet.playTogether(scaleX, scaleY, alpha);
animatorSet.setDuration(1500);  // 低风险
// animatorSet.setDuration(800);  // 高风险
```

#### 动画循环

```java
animatorSet.addListener(new Animator.AnimatorListener() {
    @Override
    public void onAnimationEnd(Animator animation) {
        // 自动重新开始
        animatorSet.start();
    }
});
```

### 全屏设置

```java
// 隐藏系统UI
getWindow().setFlags(
    WindowManager.LayoutParams.FLAG_FULLSCREEN,
    WindowManager.LayoutParams.FLAG_FULLSCREEN
);

// 保持屏幕常亮
getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

// 沉浸式模式
getWindow().getDecorView().setSystemUiVisibility(
    View.SYSTEM_UI_FLAG_FULLSCREEN |
    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
);
```

---

## 文件结构

### 代码文件

```
app/src/main/java/com/autoai/sentrymode/ui/
└── WarningActivity.java                 // 警告界面Activity (~320行)

app/src/main/res/
├── layout/
│   └── activity_warning.xml             // 警告界面布局
├── drawable/
│   ├── circle_pulse_outer.xml           // 外圈（粉色）
│   ├── circle_pulse_middle.xml          // 中圈（粉色）
│   ├── circle_pulse_inner.xml           // 内圈（粉色）
│   ├── circle_pulse_outer_alert.xml     // 外圈（红色）
│   ├── circle_pulse_middle_alert.xml    // 中圈（红色）
│   ├── circle_pulse_inner_alert.xml     // 内圈（红色）
│   └── ic_warning.xml                   // 警告图标
└── values/
    └── themes.xml                       // 全屏主题
```

### 资源文件

#### 圆圈Drawable示例（粉色外圈）

```xml
<shape xmlns:android="http://schemas.android.com/apk/res/android"
    android:shape="oval">
    <stroke
        android:width="2dp"
        android:color="#80FF69B4" />
    <solid android:color="#00000000" />
</shape>
```

#### 全屏主题

```xml
<style name="Theme.SentryMode.FullScreen" parent="Theme.SentryMode">
    <item name="windowActionBar">false</item>
    <item name="windowNoTitle">true</item>
    <item name="android:windowFullscreen">true</item>
    <item name="android:windowBackground">@android:color/black</item>
</style>
```

---

## 集成到状态机

### 触发时机

警告界面应该在以下状态转换时触发：

1. **INACTIVE → ACTIVE**: 哨兵模式激活时（低风险）
2. **PRE_ARMED → ACTIVE**: 预警倒计时结束时（低风险）
3. **PAUSED → ACTIVE**: 暂停后检测到风险时（高风险）
4. **ACTIVE状态中检测到RiskDetectedEvent**: 检测到风险事件时（高风险）

### 集成示例

```java
// 在SentrySideEffectExecutor.java中

@Override
public void onEnterState(SentryState newState, SentryEvent event) {
    switch (newState) {
        case ACTIVE:
            // 判断风险等级
            int riskLevel = determineRiskLevel(event);
            showWarningActivity(riskLevel);
            break;
        // ... 其他状态
    }
}

private void showWarningActivity(int riskLevel) {
    Intent intent = new Intent(context, WarningActivity.class);
    intent.putExtra(WarningActivity.EXTRA_RISK_LEVEL, riskLevel);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(intent);
}

private int determineRiskLevel(SentryEvent event) {
    if (event instanceof RiskDetectedEvent) {
        return WarningActivity.RISK_LEVEL_HIGH;
    }
    return WarningActivity.RISK_LEVEL_LOW;
}
```

---

## 测试指南

### 手动测试

在MainActivity中提供了两个测试按钮：

1. **低风险警示**: 点击"低风险警示"按钮
   - 验证粉色圆圈显示
   - 验证缓慢脉动动画
   - 验证文字"哨兵模式已激活"

2. **高风险警报**: 点击"高风险警报"按钮
   - 验证红色圆圈显示
   - 验证快速脉动动画
   - 验证文字"检测到高风险情况"

### 测试清单

- [ ] 全屏显示正常（无状态栏/导航栏）
- [ ] 屏幕保持常亮
- [ ] 脉动动画流畅运行
- [ ] 时间显示实时更新（每秒）
- [ ] 粉色/红色主题切换正常
- [ ] 返回键被禁用
- [ ] 横屏模式正常
- [ ] 动画资源释放（onDestroy）

---

## 性能优化

### 动画优化

- 使用View属性动画（Property Animation）而非帧动画
- 动画结束后自动重启，避免创建新对象
- 在onDestroy中取消动画，避免内存泄漏

### 资源管理

```java
@Override
protected void onDestroy() {
    super.onDestroy();

    // 停止动画
    if (pulseAnimation != null) {
        pulseAnimation.cancel();
        pulseAnimation = null;
    }

    // 停止时间更新
    timeHandler.removeCallbacks(timeUpdateRunnable);
}
```

---

## 已知限制

1. **返回键禁用**: 用户无法通过返回键退出警告界面，需要通过代码finish()
2. **单一实例**: 使用singleTask模式，同时只能显示一个警告界面
3. **横屏模式**: 强制横屏显示，适配车载屏幕

---

## 未来优化

### P1 优先级

- [ ] 添加关闭按钮（超时自动关闭）
- [ ] 支持自定义颜色主题
- [ ] 添加声音/震动提示

### P2 优先级

- [ ] 添加风险事件详情显示
- [ ] 支持多级风险等级（LOW/MEDIUM/HIGH/CRITICAL）
- [ ] 添加录制指示器

### P3 优先级

- [ ] 自定义动画效果
- [ ] 支持竖屏模式
- [ ] 多语言支持

---

## 相关文档

- [功能清单](FEATURE_CHECKLIST.md)
- [状态机设计](../sentrymode/ARCHITECTURE_REFACTOR_DESIGN.md)
- [UI测试层文档](WARNING_UI_IMPLEMENTATION_SUMMARY.md)

---

**文档维护**: 持续更新
**负责人**: ICC Team
**最后更新**: 2026-01-02
