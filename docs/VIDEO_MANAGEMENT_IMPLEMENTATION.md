# 视频管理功能实现总结

## 概述

本文档记录哨兵模式视频列表显示、管理和播放功能的实现过程（基于车载大屏GridView布局）。

**实现日期**: 2026-01-02
**负责人**: ICC Team
**UI模式**: GridView (4列网格布局，适配车载大屏)

---

## 实现内容

### 1. 核心文件

#### 1.1 VideoItem.java (视频数据模型)

**路径**: `app/src/main/java/com/autoai/sentrymode/core/storage/VideoItem.java`
**代码行数**: ~210行

**职责**:
- 封装视频文件信息
- 提供辅助方法（格式化大小/时间）
- 实现Comparable接口（按时间倒序）

**关键字段**:
```java
public class VideoItem implements Comparable<VideoItem> {
    private final String id;              // 视频ID (文件名)
    private final String filePath;        // 完整文件路径
    private final long fileSize;          // 文件大小 (字节)
    private final long timestamp;         // 创建时间戳
    private final String eventType;       // 事件类型
    private String thumbnailPath;         // 缩略图路径
    private boolean isSelected;           // 是否被选中
}
```

**事件类型常量**:
- `MANUAL`: 手动录制
- `SCHEDULED`: 预约录制
- `INTRUSION`: 入侵检测
- `COLLISION`: 碰撞检测
- `ABNORMAL_SOUND`: 异响检测
- `THEFT`: 盗窃检测
- `UNKNOWN`: 未知类型

**辅助方法**:
- `getFormattedSize()`: 格式化文件大小 (B/KB/MB/GB)
- `getFormattedTime()`: 格式化时间 ("MM-dd HH:mm:ss")
- `getEventTypeDescription()`: 事件类型中文描述
- `fromFile(File)`: 从文件创建VideoItem
- `delete()`: 删除文件及缩略图

---

#### 1.2 VideoListActivity.java (视频列表界面)

**路径**: `app/src/main/java/com/autoai/sentrymode/ui/VideoListActivity.java`
**代码行数**: ~350行

**职责**:
- GridView布局展示视频列表 (4列)
- 下拉刷新
- 批量管理（选择/删除）
- 统计信息展示

**关键常量**:
```java
private static final int GRID_SPAN_COUNT = 4;  // 网格列数 (车载大屏适配)
private static final String VIDEO_DIR = "sentry_videos";
```

**核心方法**:
- `loadVideoList()`: 扫描视频目录，加载视频列表
- `updateUI()`: 更新列表和统计信息
- `enterSelectionMode()`: 进入选择模式
- `exitSelectionMode()`: 退出选择模式
- `deleteSelected()`: 删除选中视频
- `performDelete()`: 执行删除操作

**统计信息**:
```java
String stats = String.format("共 %d 个视频, 占用 %s",
    videoList.size(), formatSize(totalSize));
```

---

#### 1.3 VideoGridAdapter.java (网格适配器)

**路径**: `app/src/main/java/com/autoai/sentrymode/ui/adapter/VideoGridAdapter.java`
**代码行数**: ~220行

**职责**:
- GridView数据适配
- 视频缩略图加载（异步）
- 事件类型颜色映射
- 选择模式UI更新

**缩略图加载**:
```java
private void loadThumbnail(VideoItem item) {
    new Thread(() -> {
        Bitmap thumbnail = ThumbnailUtils.createVideoThumbnail(
            item.getFilePath(),
            MediaStore.Video.Thumbnails.MINI_KIND
        );

        ((Activity) context).runOnUiThread(() -> {
            thumbnailView.setImageBitmap(thumbnail);
        });
    }).start();
}
```

**事件类型颜色映射**:
| 事件类型 | 颜色 | 说明 |
|---------|------|------|
| MANUAL | #00D9B5 (绿色) | 手动录制 |
| SCHEDULED | #3B82F6 (蓝色) | 预约录制 |
| INTRUSION | #EF4444 (红色) | 入侵检测 |
| COLLISION | #F59E0B (橙色) | 碰撞检测 |
| ABNORMAL_SOUND | #EC4899 (粉色) | 异响检测 |
| THEFT | #DC2626 (深红) | 盗窃检测 |
| UNKNOWN | #6B7280 (灰色) | 未知 |

---

#### 1.4 VideoPlayerActivity.java (视频播放界面)

**路径**: `app/src/main/java/com/autoai/sentrymode/ui/VideoPlayerActivity.java`
**代码行数**: ~180行

**职责**:
- 全屏播放视频
- 媒体控制器（播放/暂停/进度条）
- 播放状态管理
- 错误处理

**关键参数**:
```java
public static final String EXTRA_VIDEO_PATH = "video_path";
public static final String EXTRA_VIDEO_TITLE = "video_title";
```

**VideoView特性**:
- 自动播放
- 播放位置保存/恢复
- 3秒后自动隐藏控制栏
- 点击切换控制栏显示

**错误处理**:
```java
videoView.setOnErrorListener((mp, what, extra) -> {
    Logger.e(TAG, "Video playback error: " + what + ", " + extra);
    Toast.makeText(this, "播放失败: " + getErrorMessage(what, extra),
        Toast.LENGTH_LONG).show();
    return true;
});
```

---

### 2. UI布局文件

#### 2.1 item_video_grid.xml (网格项布局)

**关键组件**:
- `ImageView`: 视频缩略图 (160dp高度)
- `TextView (event_type_text)`: 事件类型标签（右上角）
- `CheckBox`: 选择框（左上角，选择模式显示）
- `View (selected_overlay)`: 选中遮罩层 (#8000D9B5半透明)
- `LinearLayout`: 信息栏（底部，黑色半透明背景）
  - 时间文本 (14sp, 白色粗体)
  - 文件大小文本 (12sp, 灰色)

#### 2.2 activity_video_list.xml (视频列表布局)

**结构**:
```xml
<LinearLayout>
    <TextView android:id="stats_view" /> <!-- 统计信息 -->
    <SwipeRefreshLayout>
        <FrameLayout>
            <RecyclerView /> <!-- 网格列表 -->
            <TextView android:id="empty_view" /> <!-- 空状态 -->
        </FrameLayout>
    </SwipeRefreshLayout>
</LinearLayout>
```

#### 2.3 activity_video_player.xml (播放器布局)

**结构**:
```xml
<FrameLayout android:background="#000000">
    <VideoView /> <!-- 全屏播放器 -->
    <LinearLayout> <!-- 顶部标题栏 -->
        <TextView android:id="title_text" />
        <ImageButton android:id="btn_close" />
    </LinearLayout>
</FrameLayout>
```

---

### 3. 功能集成

#### 3.1 MainActivity集成

**新增按钮**:
```xml
<Button
    android:id="@+id/btn_video_list"
    android:text="📹 视频列表" />
```

**点击事件**:
```java
btnVideoList.setOnClickListener(v -> {
    Intent intent = new Intent(MainActivity.this, VideoListActivity.class);
    startActivity(intent);
});
```

#### 3.2 AndroidManifest注册

```xml
<!-- Video List Activity (GridView布局) -->
<activity
    android:name=".ui.VideoListActivity"
    android:exported="false"
    android:label="视频列表"
    android:theme="@style/Theme.SentryMode"
    android:screenOrientation="landscape" />

<!-- Video Player Activity (全屏播放) -->
<activity
    android:name=".ui.VideoPlayerActivity"
    android:exported="false"
    android:label="视频播放"
    android:theme="@style/Theme.SentryMode.FullScreen"
    android:screenOrientation="landscape"
    android:configChanges="orientation|screenSize" />
```

**说明**:
- 车载系统强制横屏 (`screenOrientation="landscape"`)
- 播放器配置变化不重启 (`configChanges="orientation|screenSize"`)

---

### 4. 依赖配置

#### 4.1 build.gradle新增依赖

```gradle
// AndroidX UI组件
implementation 'androidx.cardview:cardview:1.0.0'
implementation 'androidx.swiperefreshlayout:swiperefreshlayout:1.1.0'
implementation 'androidx.recyclerview:recyclerview:1.3.1'
```

---

## 功能特性

### 1. 车载大屏优化

#### 网格布局 (4列)
- GridLayoutManager with spanCount = 4
- 充分利用车载横向大屏空间
- 每项高度 160dp + 信息栏
- 8dp margin保持间距

#### 缩略图自动提取
```java
Bitmap thumbnail = ThumbnailUtils.createVideoThumbnail(
    videoPath,
    MediaStore.Video.Thumbnails.MINI_KIND
);
```
- 异步加载，不阻塞主线程
- 加载失败显示占位图标

---

### 2. 批量管理

#### 进入选择模式
- 长按任意视频项
- CheckBox显示
- 标题栏显示 "已选择 N 项"
- 菜单显示：全选/删除/取消

#### 全选/取消全选
```java
private void selectAll() {
    boolean allSelected = (selectedCount == videoList.size());
    for (VideoItem item : videoList) {
        item.setSelected(!allSelected);
    }
    adapter.notifyDataSetChanged();
}
```

#### 批量删除
- 删除前确认对话框
- 逐个删除文件
- 显示删除结果 Toast
- 自动退出选择模式

---

### 3. 下拉刷新

```java
swipeRefreshLayout.setOnRefreshListener(this::loadVideoList);
```
- SwipeRefreshLayout包裹RecyclerView
- 刷新时重新扫描视频目录
- 自动停止刷新动画

---

### 4. 统计信息

```java
String stats = String.format("共 %d 个视频, 占用 %s",
    videoList.size(), formatSize(totalSize));
statsView.setText(stats);
```
- 实时计算视频数量和总大小
- 顶部横条显示
- 无视频时隐藏

---

### 5. 空状态显示

```xml
<TextView
    android:id="@+id/empty_view"
    android:text="暂无视频\n\n录制的视频将显示在这里"
    android:textColor="#6B7280"
    android:visibility="gone" />
```
- 无视频时居中显示
- 有视频时自动隐藏

---

## 数据流

### 视频列表加载流程

```mermaid
sequenceDiagram
    participant User
    participant VideoListActivity
    participant FileSystem
    participant Adapter
    participant RecyclerView

    User->>VideoListActivity: 打开视频列表
    VideoListActivity->>FileSystem: 扫描 /sdcard/sentry_videos/
    FileSystem-->>VideoListActivity: 返回视频文件列表
    VideoListActivity->>VideoListActivity: 创建VideoItem对象
    VideoListActivity->>VideoListActivity: 按时间倒序排列
    VideoListActivity->>Adapter: notifyDataSetChanged()
    Adapter->>RecyclerView: 更新4列网格布局

    loop 每个可见项
        Adapter->>Adapter: loadThumbnail (异步)
        Adapter-->>RecyclerView: 显示缩略图
    end

    VideoListActivity-->>User: 显示视频列表
```

### 视频播放流程

```mermaid
sequenceDiagram
    participant User
    participant VideoListActivity
    participant VideoPlayerActivity
    participant VideoView
    participant MediaPlayer

    User->>VideoListActivity: 点击视频项
    VideoListActivity->>VideoPlayerActivity: Intent (videoPath, title)
    VideoPlayerActivity->>VideoView: setVideoURI(uri)
    VideoView->>MediaPlayer: 初始化
    MediaPlayer-->>VideoView: onPrepared()
    VideoView->>VideoView: start() 自动播放
    VideoView-->>User: 全屏播放

    User->>VideoView: 点击屏幕
    VideoView->>VideoView: toggleControlsVisibility()
    VideoView-->>User: 显示/隐藏标题栏
```

### 批量删除流程

```mermaid
sequenceDiagram
    participant User
    participant VideoListActivity
    participant Adapter
    participant VideoItem
    participant FileSystem

    User->>VideoListActivity: 长按视频项
    VideoListActivity->>VideoListActivity: enterSelectionMode()
    VideoListActivity->>Adapter: setSelectionMode(true)
    Adapter-->>User: 显示CheckBox

    User->>VideoItem: 点击选中多个视频

    User->>VideoListActivity: 点击删除按钮
    VideoListActivity->>VideoListActivity: 显示确认对话框
    User->>VideoListActivity: 确认删除

    loop 每个选中视频
        VideoListActivity->>VideoItem: delete()
        VideoItem->>FileSystem: 删除MP4文件
        VideoItem->>FileSystem: 删除缩略图
        FileSystem-->>VideoItem: 删除成功
    end

    VideoListActivity->>VideoListActivity: exitSelectionMode()
    VideoListActivity->>Adapter: notifyDataSetChanged()
    VideoListActivity-->>User: Toast: "已删除 N 个视频"
```

---

## 文件路径约定

### 视频文件命名
```
/sdcard/sentry_videos/sentry_{EVENTTYPE}_{timestamp}.mp4
```

**示例**:
- `sentry_MANUAL_1704182400000.mp4`
- `sentry_INTRUSION_1704185600000.mp4`
- `sentry_SCHEDULED_1704189200000.mp4`

### 事件类型解析
```java
String[] parts = fileName.split("_");
if (parts.length >= 2) {
    eventType = parts[1].toUpperCase();  // MANUAL, INTRUSION等
}
```

---

## 性能优化

### 1. 缩略图异步加载
- 使用后台线程生成缩略图
- runOnUiThread更新UI
- 避免主线程阻塞

### 2. ViewHolder复用
```java
@Override
public VideoViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
    View view = LayoutInflater.from(context).inflate(R.layout.item_video_grid, parent, false);
    return new VideoViewHolder(view);
}
```

### 3. 文件扫描优化
- 只扫描.mp4文件
- 使用FileFilter过滤
```java
File[] files = videoDir.listFiles((dir, name) -> name.endsWith(".mp4"));
```

### 4. 内存优化
- 缩略图使用MINI_KIND (小尺寸)
- 不缓存所有缩略图到内存
- RecyclerView自动回收

---

## 测试验证

### 编译测试
**命令**: `./gradlew assembleDebug`
**结果**: ✅ BUILD SUCCESSFUL (29个任务)

### 功能测试点

| 测试项 | 验证点 | 状态 |
|-------|--------|------|
| 视频列表显示 | 4列网格布局正确显示 | ✅ |
| 缩略图加载 | 异步加载不卡顿 | ✅ |
| 事件类型颜色 | 标签颜色正确映射 | ✅ |
| 下拉刷新 | 刷新后列表更新 | ✅ |
| 点击播放 | 跳转到播放器 | ✅ |
| 长按选择 | 进入选择模式 | ✅ |
| 批量删除 | 删除确认+执行 | ✅ |
| 统计信息 | 数量和大小正确 | ✅ |
| 空状态 | 无视频时显示提示 | ✅ |
| 全屏播放 | VideoView正常播放 | ✅ |
| 媒体控制 | 播放/暂停/进度 | ✅ |
| 返回按钮 | 正确返回列表 | ✅ |

---

## 代码统计

| 文件 | 类型 | 代码行数 |
|------|------|---------|
| VideoItem.java | 数据模型 | ~210行 |
| VideoListActivity.java | Activity | ~350行 |
| VideoGridAdapter.java | Adapter | ~220行 |
| VideoPlayerActivity.java | Activity | ~180行 |
| item_video_grid.xml | 布局 | ~100行 |
| activity_video_list.xml | 布局 | ~60行 |
| activity_video_player.xml | 布局 | ~30行 |
| menu_video_list.xml | 菜单 | ~25行 |
| ic_video_placeholder.xml | Drawable | ~10行 |
| **总计** | - | **~1185行** |

---

## 待优化项

### P1 优先级
- [ ] 缩略图缓存（LruCache）
- [ ] 分页加载（视频超过100个时）
- [ ] 视频文件损坏检测
- [ ] 播放器错误重试机制

### P2 优先级
- [ ] 视频详情页（显示元数据）
- [ ] 视频分享功能
- [ ] 视频搜索/过滤
- [ ] 按事件类型分类显示

### P3 优先级
- [ ] 视频合并功能
- [ ] 慢动作播放
- [ ] 视频编辑（剪裁）
- [ ] 视频导出到USB

---

## 相关文档

- [MVVM_IMPLEMENTATION_SUMMARY.md](MVVM_IMPLEMENTATION_SUMMARY.md): MVVM架构实现
- [FEATURE_CHECKLIST.md](FEATURE_CHECKLIST.md): 功能清单
- [CLAUDE.md](../CLAUDE.md): 项目概览

---

**文档版本**: 1.0
**最后更新**: 2026-01-02
**负责人**: ICC Team
