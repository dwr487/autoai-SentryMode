# UI目录结构重构说明

## 概述

按照MVVM分层架构重新组织UI目录结构，提高代码的可维护性和可读性。

**重构日期**: 2026-01-02
**负责人**: ICC Team

---

## 重构前后对比

### 重构前 (扁平化结构)

```
ui/
├── MainActivity.java
├── SettingsActivity.java
├── WarningActivity.java
├── VideoListActivity.java
├── VideoPlayerActivity.java
├── SentryViewModel.java
├── SentryUiState.java
├── WatermarkTestView.java
└── adapter/
    └── VideoGridAdapter.java
```

**问题**:
- 所有文件混在一起，难以区分职责
- Activity、ViewModel、自定义View混杂
- 不符合MVVM分层原则
- 随着文件增多会越来越混乱

---

### 重构后 (MVVM分层结构)

```
ui/
├── activity/          # Activity层 (View层)
│   ├── MainActivity.java
│   ├── SettingsActivity.java
│   ├── WarningActivity.java
│   ├── VideoListActivity.java
│   └── VideoPlayerActivity.java
├── viewmodel/         # ViewModel层
│   └── SentryViewModel.java
├── model/             # UI数据模型层
│   └── SentryUiState.java
├── adapter/           # RecyclerView适配器
│   └── VideoGridAdapter.java
└── widget/            # 自定义View组件
    └── WatermarkTestView.java
```

**优势**:
- ✅ 职责清晰：Activity、ViewModel、Model分离
- ✅ 符合MVVM架构规范
- ✅ 易于定位文件：按类型分类
- ✅ 易于扩展：新增文件有明确归属
- ✅ 便于代码审查和维护

---

## 分层说明

### 1. activity/ (View层)

**职责**:
- 界面展示和用户交互
- 观察ViewModel的LiveData
- 不包含业务逻辑

**文件列表**:
```java
package com.autoai.sentrymode.ui.activity;

- MainActivity.java          // 主界面 (测试入口)
- SettingsActivity.java       // 预约设置界面
- WarningActivity.java        // 全屏警告界面
- VideoGridActivity.java      // 视频网格 (GridView 4列布局)
- VideoPlayerActivity.java    // 视频播放器 (全屏)
```

**设计原则**:
- 只负责UI渲染
- 通过ViewModel访问数据
- 使用LiveData观察状态变化
- 不直接调用Repository

---

### 2. viewmodel/ (ViewModel层)

**职责**:
- 管理UI状态数据
- 响应用户操作
- 调用Repository执行业务逻辑
- 提供LiveData供Activity观察

**文件列表**:
```java
package com.autoai.sentrymode.ui.viewmodel;

- SentryViewModel.java  // 哨兵模式ViewModel
```

**设计原则**:
- 继承AndroidViewModel
- 不持有Activity引用
- 只暴露不可变LiveData
- 生命周期安全

---

### 3. model/ (UI数据模型层)

**职责**:
- 封装UI所需的数据结构
- 提供数据格式化方法
- 不可变数据类

**文件列表**:
```java
package com.autoai.sentrymode.ui.model;

- SentryUiState.java  // UI状态数据类
```

**设计原则**:
- 所有字段final (不可变)
- 提供辅助方法 (格式化)
- 纯数据对象，无业务逻辑

---

### 4. adapter/ (适配器层)

**职责**:
- RecyclerView数据适配
- ViewHolder复用
- UI绑定逻辑

**文件列表**:
```java
package com.autoai.sentrymode.ui.adapter;

- VideoGridAdapter.java  // 视频网格适配器
```

**设计原则**:
- 继承RecyclerView.Adapter
- 实现ViewHolder模式
- 处理点击/长按事件

---

### 5. widget/ (自定义View层)

**职责**:
- 自定义UI组件
- 封装复杂UI逻辑
- 可复用组件

**文件列表**:
```java
package com.autoai.sentrymode.ui.widget;

- WatermarkTestView.java  // 水印测试视图 (GLSurfaceView)
```

**设计原则**:
- 继承View/ViewGroup
- 提供自定义属性
- 封装内部实现

---

## 修改清单

### 1. Java文件移动

| 原路径 | 新路径 | 类型 |
|--------|--------|------|
| ui/MainActivity.java | ui/activity/MainActivity.java | Activity |
| ui/SettingsActivity.java | ui/activity/SettingsActivity.java | Activity |
| ui/WarningActivity.java | ui/activity/WarningActivity.java | Activity |
| ui/VideoGridActivity.java | ui/activity/VideoGridActivity.java | Activity |
| ui/VideoPlayerActivity.java | ui/activity/VideoPlayerActivity.java | Activity |
| ui/SentryViewModel.java | ui/viewmodel/SentryViewModel.java | ViewModel |
| ui/SentryUiState.java | ui/model/SentryUiState.java | Model |
| ui/WatermarkTestView.java | ui/widget/WatermarkTestView.java | Widget |

### 2. Package声明修改

**Activity文件**:
```java
// 修改前
package com.autoai.sentrymode.ui;

// 修改后
package com.autoai.sentrymode.ui.activity;
```

**ViewModel文件**:
```java
// 修改前
package com.autoai.sentrymode.ui;

// 修改后
package com.autoai.sentrymode.ui.viewmodel;

// 新增import
import com.autoai.sentrymode.ui.model.SentryUiState;
```

**Model文件**:
```java
// 修改前
package com.autoai.sentrymode.ui;

// 修改后
package com.autoai.sentrymode.ui.model;
```

**Widget文件**:
```java
// 修改前
package com.autoai.sentrymode.ui;

// 修改后
package com.autoai.sentrymode.ui.widget;
```

### 3. Import语句修改

**MainActivity.java**:
```java
// 新增import
import com.autoai.sentrymode.ui.viewmodel.SentryViewModel;
import com.autoai.sentrymode.ui.widget.WatermarkTestView;
```

### 4. AndroidManifest.xml修改

```xml
<!-- 修改前 -->
<activity android:name=".ui.MainActivity" />
<activity android:name=".ui.SettingsActivity" />
<activity android:name=".ui.WarningActivity" />
<activity android:name=".ui.VideoGridActivity" />
<activity android:name=".ui.VideoPlayerActivity" />

<!-- 修改后 -->
<activity android:name=".ui.activity.MainActivity" />
<activity android:name=".ui.activity.SettingsActivity" />
<activity android:name=".ui.activity.WarningActivity" />
<activity android:name=".ui.activity.VideoGridActivity" />
<activity android:name=".ui.activity.VideoPlayerActivity" />
```

### 5. 布局文件修改

**activity_main.xml**:
```xml
<!-- 修改前 -->
<com.autoai.sentrymode.ui.WatermarkTestView />

<!-- 修改后 -->
<com.autoai.sentrymode.ui.widget.WatermarkTestView />
```

---

## 编译验证

**命令**:
```bash
./gradlew clean assembleDebug
```

**结果**:
```
BUILD SUCCESSFUL in 2s
29 actionable tasks: 10 executed, 19 up-to-date
```

✅ 所有文件编译通过，无错误

---

## 后续扩展规划

### 未来可能新增的目录

#### fragment/ (Fragment层)
```java
package com.autoai.sentrymode.ui.fragment;

- StatusFragment.java      // 状态监控Fragment
- SettingsFragment.java    // 通用设置Fragment
```

**使用场景**: 平板/大屏多窗口布局

#### dialog/ (对话框层)
```java
package com.autoai.sentrymode.ui.dialog;

- ConfirmDialog.java       // 确认对话框
- ProgressDialog.java      // 进度对话框
```

**使用场景**: 统一对话框样式

#### util/ (UI工具类)
```java
package com.autoai.sentrymode.ui.util;

- UiHelper.java            // UI辅助方法
- AnimationHelper.java     // 动画辅助
```

**使用场景**: UI层通用工具

---

## 开发规范

### 1. 文件命名

- **Activity**: XxxActivity.java (如 MainActivity.java)
- **ViewModel**: XxxViewModel.java (如 SentryViewModel.java)
- **Model**: XxxUiState.java 或 XxxModel.java
- **Adapter**: XxxAdapter.java (如 VideoGridAdapter.java)
- **Widget**: XxxView.java (如 WatermarkTestView.java)

### 2. Package组织

- 按功能模块垂直分层，而非按类型水平分层
- 同一功能的Activity、ViewModel、Model放在对应目录
- 避免过度分层（不超过3级）

### 3. 依赖关系

```
Activity → ViewModel → Repository
   ↓           ↓
 Model      Model
```

- Activity不直接调用Repository
- ViewModel不持有Activity引用
- Model是纯数据对象

---

## 参考资料

- [Android官方MVVM指南](https://developer.android.com/jetpack/guide)
- [AndroidX ViewModel文档](https://developer.android.com/topic/libraries/architecture/viewmodel)
- [Google Architecture Samples](https://github.com/android/architecture-samples)

---

**文档版本**: 1.0
**最后更新**: 2026-01-02
**负责人**: ICC Team
