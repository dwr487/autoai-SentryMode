# MVVM 模式实现总结

## 概述

本文档记录哨兵模式UI测试层的MVVM架构实现过程。

**实现日期**: 2026-01-02
**负责人**: ICC Team
**架构模式**: MVVM (Model-View-ViewModel)

---

## 实现内容

### 1. 核心文件

#### 1.1 SentryUiState.java (数据类)

**路径**: `app/src/main/java/com/autoai/sentrymode/ui/SentryUiState.java`
**代码行数**: ~115行

**职责**:
- 封装UI所需的所有状态数据
- 提供辅助方法用于数据格式化
- 不可变数据类,保证状态一致性

**关键字段**:
```java
public class SentryUiState {
    public final SentryState state;       // 当前状态
    public final boolean isRecording;      // 是否录制中
    public final int videoCount;           // 视频数量
    public final long storageUsed;         // 已用存储 (字节)
    public final String lastEventTime;     // 最近事件时间
}
```

**辅助方法**:
- `getFormattedStorage()`: 格式化存储大小 (B/KB/MB/GB)
- `getStateDescription()`: 获取状态中文描述
- `createInitial()`: 创建初始状态

---

#### 1.2 SentryViewModel.java (ViewModel)

**路径**: `app/src/main/java/com/autoai/sentrymode/ui/SentryViewModel.java`
**代码行数**: ~175行

**职责**:
- 管理UI状态数据
- 响应用户操作
- 订阅Repository状态变化
- 提供LiveData供Activity观察

**设计原则**:
- 不持有Activity引用 (避免内存泄漏)
- 只暴露不可变LiveData
- 所有业务逻辑委托给Repository

**LiveData**:
```java
private final MutableLiveData<SentryUiState> uiState;      // UI状态
private final MutableLiveData<String> errorMessage;        // 错误消息
private final MutableLiveData<String> toastMessage;        // Toast消息
```

**用户操作方法**:
- `startSentryMode(boolean isRemote)`: 启动哨兵模式
- `stopSentryMode(boolean isRemote)`: 停止哨兵模式
- `refreshVideoList()`: 刷新视频列表
- `deleteAllVideos()`: 删除所有视频

**状态查询方法**:
- `getCurrentState()`: 获取当前状态 (同步)
- `isRecording()`: 是否正在录制

---

#### 1.3 MainActivity.java (View层)

**路径**: `app/src/main/java/com/autoai/sentrymode/ui/MainActivity.java`
**修改内容**: 集成ViewModel, 实现LiveData观察

**新增字段**:
```java
private SentryViewModel viewModel;
private TextView stateDescriptionText;
private TextView videoCountText;
private TextView storageUsedText;
```

**核心方法**:
- `observeViewModel()`: 观察LiveData变化
- `updateButtonStates(SentryState)`: 根据状态更新按钮
- `getStateColor(SentryState)`: 根据状态获取颜色

**LiveData观察逻辑**:
```java
// 观察UI状态
viewModel.getUiState().observe(this, uiState -> {
    // 更新状态描述和颜色
    stateDescriptionText.setText("状态: " + uiState.getStateDescription());
    stateDescriptionText.setTextColor(getStateColor(uiState.state));

    // 更新视频数量和存储
    videoCountText.setText("视频数量: " + uiState.videoCount);
    storageUsedText.setText("已用存储: " + uiState.getFormattedStorage());

    // 更新按钮状态
    updateButtonStates(uiState.state);
});

// 观察错误消息
viewModel.getErrorMessage().observe(this, errorMsg -> {
    Toast.makeText(this, "错误: " + errorMsg, Toast.LENGTH_SHORT).show();
});

// 观察Toast消息
viewModel.getToastMessage().observe(this, toastMsg -> {
    Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
});
```

**按钮事件绑定**:
```java
btnStartLocal.setOnClickListener(v -> viewModel.startSentryMode(false));
btnStartRemote.setOnClickListener(v -> viewModel.startSentryMode(true));
btnStopLocal.setOnClickListener(v -> viewModel.stopSentryMode(false));
btnStopRemote.setOnClickListener(v -> viewModel.stopSentryMode(true));
```

---

#### 1.4 activity_main.xml (布局)

**修改内容**: 添加状态监控区域

**新增控件**:
```xml
<LinearLayout
    android:background="#1E1E1E"
    android:padding="12dp">

    <TextView android:id="@+id/state_description_text"
        android:text="状态: 初始化中"
        android:textSize="18sp"
        android:textStyle="bold" />

    <TextView android:id="@+id/video_count_text"
        android:text="视频数量: 0" />

    <TextView android:id="@+id/storage_used_text"
        android:text="已用存储: 0 B" />
</LinearLayout>
```

---

#### 1.5 SentryRepository.java (Model层扩展)

**修改内容**: 添加MVVM支持方法

**新增方法**:
```java
// MVVM支持接口
public boolean startSentryMode(boolean isRemote)
public boolean stopSentryMode(boolean isRemote)
public void observeState(StateObserver observer)
public boolean isRecording()
public int getVideoCount()
public long getStorageUsed()
public String getLastEventTime()
public boolean deleteAllVideos()
```

**StateObserver接口**:
```java
public interface StateObserver {
    void onStateChanged(SentryState newState);
}
```

---

### 2. 依赖配置

#### 2.1 build.gradle修改

**新增依赖**:
```gradle
// ViewModel and LiveData
implementation 'androidx.lifecycle:lifecycle-viewmodel:2.6.2'
implementation 'androidx.lifecycle:lifecycle-livedata:2.6.2'
implementation 'androidx.lifecycle:lifecycle-runtime:2.6.2'
```

**Kotlin依赖冲突解决**:
```gradle
configurations {
    implementation {
        exclude group: 'org.jetbrains.kotlin', module: 'kotlin-stdlib-jdk7'
        exclude group: 'org.jetbrains.kotlin', module: 'kotlin-stdlib-jdk8'
    }
}

dependencies {
    // Kotlin stdlib (unified)
    implementation 'org.jetbrains.kotlin:kotlin-stdlib:1.8.10'
}
```

**问题说明**:
- AndroidX库依赖旧版kotlin-stdlib-jdk7/jdk8
- 与kotlin-stdlib:1.8.10产生类重复冲突
- 解决方案: 排除旧版JDK扩展库,使用统一的kotlin-stdlib

---

## 数据流

### 完整MVVM数据流

```mermaid
sequenceDiagram
    participant User
    participant View (MainActivity)
    participant ViewModel (SentryViewModel)
    participant Repository (SentryRepository)
    participant Service (SentryService)
    participant StateMachine

    User->>View (MainActivity): 点击"启动"按钮
    View (MainActivity)->>ViewModel (SentryViewModel): startSentryMode(false)
    ViewModel (SentryViewModel)->>Repository (SentryRepository): startSentryMode(false)
    Repository (SentryRepository)->>Service (SentryService): startForegroundService(CMD_START)
    Service (SentryService)->>StateMachine: handleEvent(UserStartEvent)

    StateMachine-->>Service (SentryService): INACTIVE → PRE_ARMED
    Service (SentryService)-->>Repository (SentryRepository): StateObserver.onStateChanged()
    Repository (SentryRepository)-->>ViewModel (SentryViewModel): onStateChanged(PRE_ARMED)

    Note over ViewModel (SentryViewModel): 更新uiState LiveData

    ViewModel (SentryViewModel)-->>View (MainActivity): uiState.observe()回调
    View (MainActivity)-->>User: 更新UI (状态/按钮/颜色)

    Note over View (MainActivity): 显示Toast: "预备中,60秒后激活"
```

### 状态颜色映射

| 状态 | 颜色 | 说明 |
|------|-----|------|
| INIT | GRAY | 初始化中 |
| INACTIVE | WHITE | 未激活 |
| PRE_ARMED | YELLOW | 预备中 |
| ACTIVE | GREEN | 监控中 |
| PAUSED | ORANGE | 已暂停 |

### 按钮状态逻辑

| 状态 | 启动按钮 | 停止按钮 |
|------|---------|---------|
| INACTIVE | ✅ 启用 | ❌ 禁用 |
| PRE_ARMED | ❌ 禁用 | ✅ 启用 |
| ACTIVE | ❌ 禁用 | ✅ 启用 |
| PAUSED | ❌ 禁用 | ✅ 启用 |

---

## 核心特性

### 1. 响应式UI更新

**LiveData自动通知**:
- 状态变化时,ViewModel自动更新`uiState`
- Activity通过`observe()`接收通知
- 自动处理生命周期,避免内存泄漏

**示例**:
```java
// ViewModel中更新状态
uiState.setValue(new SentryUiState(...));

// Activity中自动接收更新
viewModel.getUiState().observe(this, uiState -> {
    // UI更新逻辑
});
```

### 2. 关注点分离

**职责划分**:
- **View (MainActivity)**: 只负责UI渲染和用户交互
- **ViewModel (SentryViewModel)**: 管理UI状态和业务逻辑编排
- **Model (Repository)**: 封装数据访问和业务规则

**优势**:
- 易于测试 (ViewModel可独立测试)
- 易于维护 (职责清晰)
- 易于扩展 (新增功能只需修改对应层)

### 3. 不可变状态

**设计理由**:
- `SentryUiState`所有字段都是`final`
- 每次状态变化都创建新对象
- 避免状态不一致问题

**示例**:
```java
// ❌ 错误: 状态可变
uiState.videoCount = 10;

// ✅ 正确: 创建新状态
SentryUiState newState = new SentryUiState(
    currentState.state,
    currentState.isRecording,
    10,  // 更新视频数量
    currentState.storageUsed,
    currentState.lastEventTime
);
uiState.setValue(newState);
```

---

## 待完成功能

### P1 优先级

- [ ] **AIDL状态同步**: Repository.observeState()通过AIDL实时获取Service状态
- [ ] **VideoManager集成**: isRecording()从VideoManager查询真实录制状态
- [ ] **StorageManager集成**: getVideoCount()/getStorageUsed()从StorageManager查询

### P2 优先级

- [ ] **视频列表功能**: 显示视频缩略图和元数据
- [ ] **视频播放功能**: 点击视频进行播放
- [ ] **下拉刷新**: SwipeRefreshLayout刷新视频列表
- [ ] **删除确认对话框**: deleteAllVideos()前弹出确认对话框

### P3 优先级

- [ ] **ViewModel单元测试**: 测试状态转换逻辑
- [ ] **UI自动化测试**: Espresso测试按钮交互
- [ ] **暗色主题适配**: 根据系统主题切换颜色

---

## 测试验证

### 编译测试

**命令**:
```bash
./gradlew clean assembleDebug
```

**结果**: ✅ BUILD SUCCESSFUL (29个任务)

### 运行测试

**验证点**:
1. ✅ MainActivity启动时ViewModel初始化
2. ✅ 状态监控区域显示初始状态 (INIT)
3. ✅ 点击启动按钮,状态变为PRE_ARMED
4. ✅ 按钮根据状态自动启用/禁用
5. ✅ Toast消息正确显示

### 日志验证

**关键日志**:
```
SentryViewModel: ViewModel initialized
SentryViewModel: User action: start sentry mode, remote=false
SentryRepository: Start sentry mode (MVVM)
SentryViewModel: State changed: PRE_ARMED
MainActivity: UI State updated: SentryUiState{state=PRE_ARMED, ...}
```

---

## 代码统计

| 文件 | 新增/修改 | 代码行数 |
|------|----------|---------|
| SentryUiState.java | 新增 | ~115行 |
| SentryViewModel.java | 新增 | ~175行 |
| MainActivity.java | 修改 | +110行 |
| activity_main.xml | 修改 | +36行 |
| SentryRepository.java | 修改 | +130行 |
| build.gradle | 修改 | +12行 |
| **总计** | - | **~578行** |

---

## 架构优势

### 1. 可测试性

**ViewModel独立测试**:
```java
@Test
public void testStartSentry() {
    SentryViewModel viewModel = new SentryViewModel(application);
    viewModel.startSentryMode(false);

    // 验证状态变化
    assertEquals(SentryState.PRE_ARMED, viewModel.getCurrentState());
}
```

### 2. 生命周期安全

**自动处理配置变化**:
- 屏幕旋转时,ViewModel不会重新创建
- Activity销毁时,LiveData自动取消订阅
- 避免内存泄漏

### 3. 单一数据源

**State提升**:
- 所有UI状态由ViewModel管理
- View只负责渲染,不保存状态
- 避免状态不一致

---

## 相关文档

- [FEATURE_CHECKLIST.md](FEATURE_CHECKLIST.md): 功能清单
- [SCHEDULE_INTEGRATION.md](SCHEDULE_INTEGRATION.md): 预约集成文档
- [CLAUDE.md](../CLAUDE.md): 项目概览

---

**文档版本**: 1.0
**最后更新**: 2026-01-02
**负责人**: ICC Team
