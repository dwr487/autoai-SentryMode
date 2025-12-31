# 网络模块迁移文档

## 概述

本文档描述了从 legacy sentrymode 网络模块到 ICC 标准 CloudAdapter 的迁移过程。

## 架构对比

### Legacy 架构 (NetWorkHelper)

```
NetWorkHelper (单一类)
├── OkGo + Retrofit (网络库)
├── RxJava (异步处理)
├── Aliyun OSS SDK (文件上传)
└── EnvironmentManager (环境配置)
```

**问题**:
- 单一职责原则违背 (上千行代码)
- 强依赖第三方库 (OkGo, Retrofit)
- 难以测试和模拟
- 无推流控制支持

### ICC 架构 (CloudAdapter)

```
CloudAdapter (门面)
├── config/
│   ├── NetworkConfig        # 配置管理
│   └── Environment          # 环境枚举
├── api/
│   ├── HttpClient           # HTTP客户端
│   ├── EventApi             # 事件上报API
│   ├── OssApi               # OSS Token获取
│   └── StreamApi            # 推流控制 (新增)
├── oss/
│   └── OssUploader          # OSS上传管理
├── models/
│   ├── EventReport          # 事件模型
│   ├── OssToken             # Token模型
│   └── StreamControl        # 推流模型 (新增)
└── callback/
    └── NetworkCallback      # 统一回调
```

**优势**:
- 模块化设计,职责清晰
- 最小化第三方依赖 (仅 Gson + OSS SDK)
- 标准 HttpURLConnection (无需 OkGo/Retrofit)
- 易于测试和扩展
- 支持推流控制

## 核心功能迁移

### 1. 事件上报

**Legacy 实现:**
```java
// NetWorkHelper.java:151
private Observable<IResponse> reportEvent(String event, String params, long timeStamp)
```

**ICC 实现:**
```java
// CloudAdapter.java:95
public void reportEvent(String eventName, EventReport.Params params, long timestamp,
                       NetworkCallback<EventReport.Response> callback)
```

**使用示例:**
```java
CloudAdapter adapter = CloudAdapter.getInstance();

EventReport.Params params = new EventReport.Params()
    .setAlarmLevel(1)
    .setGSensor(80);

adapter.reportEvent("collision_detected", params, System.currentTimeMillis(),
    new NetworkCallback<EventReport.Response>() {
        @Override
        public void onSuccess(EventReport.Response response) {
            Logger.d("Report success");
        }

        @Override
        public void onFailure(String error) {
            Logger.e("Report failed: " + error);
        }
    });
```

### 2. OSS 文件上传

**Legacy 实现:**
```java
// NetWorkHelper.java:254
private Observable<String> uploadFile(String filePath, OssBean bean)
```

**ICC 实现:**
```java
// CloudAdapter.java:125
public void uploadFile(String filePath, OssToken ossToken,
                      NetworkCallback<String> callback)
```

**使用示例:**
```java
CloudAdapter adapter = CloudAdapter.getInstance();

// 1. 获取 OSS Token
adapter.getOssToken(new NetworkCallback<OssToken>() {
    @Override
    public void onSuccess(OssToken token) {
        // 2. 上传文件
        adapter.uploadFile("/path/to/video.mp4", token,
            new NetworkCallback<String>() {
                @Override
                public void onSuccess(String ossUrl) {
                    Logger.d("Upload success: " + ossUrl);
                }

                @Override
                public void onFailure(String error) {
                    Logger.e("Upload failed: " + error);
                }

                @Override
                public void onProgress(int progress) {
                    Logger.d("Progress: " + progress + "%");
                }
            });
    }

    @Override
    public void onFailure(String error) {
        Logger.e("Get token failed: " + error);
    }
});
```

### 3. 高优先级事件处理

**Legacy 实现:**
```java
// NetWorkHelper.java:112
private void handleHighPriorityCase(String folder)
```

**ICC 实现:**
```java
// CloudAdapter.java:143
public void handleHighPriorityEvent(String eventName, String videoPath,
                                   NetworkCallback<EventReport.Response> callback)
```

**使用示例:**
```java
CloudAdapter adapter = CloudAdapter.getInstance();

adapter.handleHighPriorityEvent("intrusion_detected", "/path/to/video.mp4",
    new NetworkCallback<EventReport.Response>() {
        @Override
        public void onSuccess(EventReport.Response response) {
            Logger.d("High priority event handled");
        }

        @Override
        public void onFailure(String error) {
            Logger.e("Failed: " + error);
        }
    });
```

### 4. 推流控制 (ICC 新增)

**使用示例:**
```java
CloudAdapter adapter = CloudAdapter.getInstance();

// 开始推流
adapter.startStream("rtmp://stream.example.com/live/cam1",
                   StreamControl.Quality.HIGH,
    new NetworkCallback<StreamControl.Response>() {
        @Override
        public void onSuccess(StreamControl.Response response) {
            Logger.d("Stream started: " + response.getData().getStreamId());
        }

        @Override
        public void onFailure(String error) {
            Logger.e("Stream failed: " + error);
        }
    });

// 停止推流
adapter.stopStream(new NetworkCallback<StreamControl.Response>() {
    @Override
    public void onSuccess(StreamControl.Response response) {
        Logger.d("Stream stopped");
    }

    @Override
    public void onFailure(String error) {
        Logger.e("Stop failed: " + error);
    }
});
```

## 配置管理

### 环境配置

ICC 架构通过 `Environment` 枚举管理环境:

```java
public enum Environment {
    DEV(1, "https://xmart.deploy-test.xiaopeng.com"),
    PRE(2, "https://xmart.deploy-test.xiaopeng.com"),
    PROD(3, "https://xmart.xiaopeng.com");
}
```

环境自动从系统属性 `persist.dd.release` 读取。

### 网络配置

所有配置集中在 `NetworkConfig`:

```java
// 超时配置
CONNECT_TIMEOUT = 15000ms
READ_TIMEOUT = 30000ms

// 重试配置
MAX_RETRY_COUNT = 3

// OSS上传配置
UPLOAD_THREAD_COUNT = 10
UPLOAD_PART_SIZE = 20MB
```

## 初始化

在 `Application.onCreate()` 中初始化:

```java
public class SentryApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        CloudAdapter.init(this);
    }

    @Override
    public void onTerminate() {
        CloudAdapter.getInstance().shutdown();
        super.onTerminate();
    }
}
```

## 测试

### 单元测试

已提供以下测试类:

- `NetworkConfigTest` - 配置管理测试
- `EventReportTest` - 事件模型测试
- `StreamControlTest` - 推流模型测试

运行测试:
```bash
./gradlew testDebugUnitTest
```

### 集成测试

可通过 Mock 服务器测试网络调用:

```java
@Test
public void testEventReportIntegration() {
    // 使用 MockWebServer 测试
}
```

## 迁移检查清单

- [x] 事件上报接口迁移
- [x] OSS Token 获取迁移
- [x] OSS 文件上传迁移
- [x] 环境配置迁移
- [x] 推流控制接口新增
- [x] 单元测试覆盖
- [ ] 视频脱敏集成 (TODO)
- [ ] 错误重试机制增强 (TODO)
- [ ] 网络状态监听 (TODO)

## API 对照表

| Legacy API | ICC API | 说明 |
|-----------|---------|------|
| `NetWorkHelper.getInstance()` | `CloudAdapter.getInstance()` | 单例获取 |
| `reportEvent()` | `reportEvent()` | 事件上报 |
| `reportDiskFull()` | `reportDiskFull()` | 磁盘满上报 |
| `getOssToken()` | `getOssToken()` | 获取OSS凭证 |
| `uploadFile()` | `uploadFile()` | 上传文件 |
| `handleHighPriorityCase()` | `handleHighPriorityEvent()` | 高优先级事件 |
| - | `startStream()` | 开始推流 (新增) |
| - | `stopStream()` | 停止推流 (新增) |
| - | `controlStream()` | 推流控制 (新增) |

## 依赖变化

### 移除的依赖
- OkGo
- Retrofit
- RxJava
- RxAndroid
- XiaoP 网络库 (lib_http, networkchannel)

### 新增的依赖
```gradle
implementation 'com.google.code.gson:gson:2.10.1'
implementation 'com.aliyun.dpa:oss-android-sdk:2.9.19'
implementation 'com.squareup.okhttp3:okhttp:4.11.0'
```

## 注意事项

1. **SystemProperties 访问**: 使用反射访问 `android.os.SystemProperties`
2. **线程安全**: 所有网络回调在主线程执行
3. **资源释放**: 应用退出时调用 `shutdown()` 释放线程池
4. **VIN 配置**: 可通过 `NetworkConfig.setVin()` 手动设置 (用于测试)

## 后续优化

1. 实现网络请求重试机制
2. 添加网络状态监听
3. 集成视频脱敏模块
4. 支持批量文件上传
5. 添加请求缓存机制