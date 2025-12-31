# 水印测试功能指南

## 概述

本项目已成功实现视频水印渲染测试模块,使用 OpenGL ES 2.0 进行实时水印渲染。

## 功能架构

```mermaid
graph TD
    A[MainActivity] -->|创建| B[WatermarkTestView]
    B -->|包含| C[WatermarkTestRenderer]
    C -->|使用| D[WatermarkRenderer]
    D -->|依赖| E[GlUtil]
    D -->|配置| F[WatermarkConfig]
    
    G[用户交互] -->|切换位置| A
    A -->|更新配置| B
    B -->|GL线程| C
    C -->|渲染| D
    
    style D fill:#90EE90
    style F fill:#FFD700
    style C fill:#87CEEB
```

## 核心组件

### 1. WatermarkConfig (水印配置)
- **位置**: `app/src/main/java/com/autoai/sentrymode/core/video/watermark/WatermarkConfig.java`
- **功能**: 
  - 水印位置 (TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT)
  - 时间戳格式与显示
  - VIN码显示
  - 自定义文本
  - 文本颜色、大小、背景色
  - 边距、内边距、行距

### 2. WatermarkRenderer (水印渲染器)
- **位置**: `app/src/main/java/com/autoai/sentrymode/core/video/watermark/WatermarkRenderer.java`
- **功能**:
  - 使用 OpenGL ES 2.0 渲染水印
  - 将文本渲染到 Bitmap
  - 将 Bitmap 上传为 OpenGL 纹理
  - 支持实时时间戳更新
  - Alpha混合实现半透明效果

### 3. WatermarkTestView (测试视图)
- **位置**: `app/src/main/java/com/autoai/sentrymode/ui/WatermarkTestView.java`
- **功能**:
  - 继承 GLSurfaceView
  - 实现测试渲染器
  - 绘制模拟视频背景
  - 叠加水印层
  - 支持动态配置更新

### 4. GlUtil (OpenGL工具类)
- **位置**: `app/src/main/java/com/autoai/sentrymode/core/video/watermark/GlUtil.java`
- **功能**:
  - Shader编译与链接
  - 纹理创建与删除
  - 顶点Buffer创建
  - Alpha混合控制
  - 错误检查

## 使用方法

### 编译APK
```bash
cd autoai-sentrymode
./gradlew assembleDebug
```

编译产物: `app/build/outputs/apk/debug/app-debug.apk`

### 安装测试
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.autoai.sentrymode/.ui.MainActivity
```

### 功能测试
1. **启动应用**:查看水印测试视图,显示默认左上角水印
2. **切换位置**:点击 RadioButton 切换水印位置 (Top Left/Right, Bottom Left/Right)
3. **观察时间戳**:水印中的时间戳每帧更新
4. **查看日志**:使用 `adb logcat | grep Watermark` 查看渲染日志

## 配置参数说明

### 默认配置
```java
WatermarkConfig config = new WatermarkConfig.Builder()
    .showTimestamp(true)                      // 显示时间戳
    .timestampFormat("yyyy-MM-dd HH:mm:ss")   // 时间格式
    .showVin(true)                             // 显示VIN码
    .vin("LSVNU61E8KN123456")                 // VIN码内容
    .customText("Sentry Mode Test")           // 自定义文本
    .position(WatermarkConfig.Position.TOP_LEFT) // 位置
    .textSize(24)                              // 字体大小
    .textColor(Color.WHITE)                    // 文本颜色
    .backgroundColor(0x80000000)               // 背景色(50%透明黑)
    .margin(16)                                // 外边距
    .build();
```

### 位置枚举
- `TOP_LEFT`: 左上角
- `TOP_RIGHT`: 右上角
- `BOTTOM_LEFT`: 左下角
- `BOTTOM_RIGHT`: 右下角

## 技术细节

### OpenGL渲染流程
```mermaid
sequenceDiagram
    participant App
    participant GLSurfaceView
    participant Renderer
    participant WatermarkRenderer
    participant OpenGL

    App->>GLSurfaceView: 创建视图
    GLSurfaceView->>Renderer: onSurfaceCreated
    Renderer->>WatermarkRenderer: initialize()
    WatermarkRenderer->>OpenGL: 创建Program & Texture
    
    loop 每一帧
        GLSurfaceView->>Renderer: onDrawFrame
        Renderer->>OpenGL: 绘制背景
        Renderer->>WatermarkRenderer: render(timestamp)
        WatermarkRenderer->>WatermarkRenderer: updateWatermarkBitmap
        WatermarkRenderer->>OpenGL: 上传纹理
        WatermarkRenderer->>OpenGL: 绘制水印
    end
    
    App->>Renderer: cleanup()
    Renderer->>WatermarkRenderer: release()
    WatermarkRenderer->>OpenGL: 删除资源
```

### Shader实现
**顶点Shader**:
```glsl
attribute vec4 aPosition;
attribute vec2 aTexCoord;
varying vec2 vTexCoord;
void main() {
    gl_Position = aPosition;
    vTexCoord = aTexCoord;
}
```

**片段Shader**:
```glsl
precision mediump float;
uniform sampler2D uTexture;
varying vec2 vTexCoord;
void main() {
    gl_FragColor = texture2D(uTexture, vTexCoord);
}
```

### 坐标系统
- **OpenGL坐标**: (-1, -1) 到 (1, 1)
- **纹理坐标**: (0, 0) 到 (1, 1)
- **屏幕坐标**: (0, 0) 到 (width, height)

## 文件结构
```
autoai-sentrymode/
├── app/src/main/java/com/autoai/sentrymode/
│   ├── core/video/watermark/
│   │   ├── WatermarkConfig.java      # 配置类
│   │   ├── WatermarkRenderer.java    # 渲染器
│   │   └── GlUtil.java               # OpenGL工具
│   └── ui/
│       ├── MainActivity.java         # 主界面 (集成测试)
│       └── WatermarkTestView.java    # 测试视图
└── app/src/main/res/layout/
    └── activity_main.xml             # 布局文件
```

## 待办事项
- [ ] 集成到视频录制流程 (EventRecorder)
- [ ] 支持视频帧纹理输入 (OES纹理)
- [ ] 优化性能 (减少Bitmap重绘)
- [ ] 添加更多水印样式 (边框、阴影)
- [ ] 支持多语言时间戳

## 编译状态
✅ Debug APK 编译成功 (app-debug.apk, 18MB)
✅ 无编译错误
✅ XML inflate构造函数已修复
⚠️ 单元测试有16个失败 (EventRecorder相关,与水印功能无关)

## 测试验证步骤
1. ✅ XML布局结构完整
2. ✅ MainActivity集成水印控件
3. ✅ RadioButton位置切换逻辑
4. ✅ 水印配置动态更新
5. ✅ OpenGL资源生命周期管理
6. ✅ APK编译成功
7. ✅ 修复XML inflate构造函数 (添加AttributeSet参数)

## 已知问题修复
### 问题1: NoSuchMethodException - 构造函数缺失
**错误信息**:
```
java.lang.NoSuchMethodException: com.autoai.sentrymode.ui.WatermarkTestView.<init>
[class android.content.Context, interface android.util.AttributeSet]
```

**原因**: 自定义View在XML中使用时,Android LayoutInflater需要 `(Context, AttributeSet)` 构造函数

**解决方案**: 添加两个构造函数
```java
public WatermarkTestView(Context context) {
    this(context, null);
}

public WatermarkTestView(Context context, AttributeSet attrs) {
    super(context, attrs);
    // ... 初始化代码
}
```

**状态**: ✅ 已修复 (2025-12-31 19:55)

---
**创建时间**: 2025-12-31  
**作者**: ICC Team
