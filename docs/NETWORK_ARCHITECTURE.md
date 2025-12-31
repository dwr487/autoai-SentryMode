# CloudAdapter 网络架构设计

## 架构图

```mermaid
graph TB
    subgraph "应用层"
        SentryService[SentryService]
        VideoManager[VideoManager]
        UI[MainActivity]
    end

    subgraph "CloudAdapter 门面层"
        CloudAdapter[CloudAdapter<br/>统一网络接口]
    end

    subgraph "API 层"
        HttpClient[HttpClient<br/>HTTP基础客户端]
        EventApi[EventApi<br/>事件上报]
        OssApi[OssApi<br/>Token获取]
        StreamApi[StreamApi<br/>推流控制]
    end

    subgraph "上传层"
        OssUploader[OssUploader<br/>OSS文件上传]
    end

    subgraph "配置层"
        NetworkConfig[NetworkConfig<br/>网络配置]
        Environment[Environment<br/>环境枚举]
    end

    subgraph "数据模型层"
        EventReport[EventReport]
        OssToken[OssToken]
        StreamControl[StreamControl]
    end

    subgraph "回调层"
        NetworkCallback[NetworkCallback<br/>统一回调接口]
    end

    subgraph "外部服务"
        TSP[TSP服务器<br/>事件上报]
        OSS[阿里云OSS<br/>文件存储]
        StreamServer[推流服务器<br/>RTMP/RTSP]
    end

    SentryService --> CloudAdapter
    VideoManager --> CloudAdapter
    UI --> CloudAdapter

    CloudAdapter --> EventApi
    CloudAdapter --> OssApi
    CloudAdapter --> StreamApi
    CloudAdapter --> OssUploader

    EventApi --> HttpClient
    OssApi --> HttpClient
    StreamApi --> HttpClient

    OssUploader -.依赖.-> OssToken

    HttpClient --> NetworkConfig
    OssUploader --> NetworkConfig
    NetworkConfig --> Environment

    EventApi -.使用.-> EventReport
    OssApi -.使用.-> OssToken
    StreamApi -.使用.-> StreamControl

    EventApi --> NetworkCallback
    OssApi --> NetworkCallback
    StreamApi --> NetworkCallback
    OssUploader --> NetworkCallback

    EventApi -->|HTTP POST| TSP
    OssApi -->|HTTP POST| TSP
    StreamApi -->|HTTP POST| TSP
    OssUploader -->|Multipart Upload| OSS

    style CloudAdapter fill:#4CAF50,stroke:#2E7D32,color:#fff
    style HttpClient fill:#2196F3,stroke:#1565C0,color:#fff
    style OssUploader fill:#FF9800,stroke:#E65100,color:#fff
    style NetworkConfig fill:#9C27B0,stroke:#6A1B9A,color:#fff
```

## 模块职责

### 1. CloudAdapter (门面层)

**职责**: 统一网络服务入口,封装实现细节

**核心方法**:
```java
// 事件上报
void reportEvent(String eventName, EventReport.Params params, ...)
void reportDiskFull(...)
void reportLowPriorityEvent(...)

// OSS 上传
void getOssToken(...)
void uploadFile(String filePath, OssToken token, ...)
void uploadAndDeleteFile(...)

// 高优先级事件
void handleHighPriorityEvent(String eventName, String videoPath, ...)

// 推流控制
void startStream(String streamUrl, String quality, ...)
void stopStream(...)
void controlStream(StreamControl.Request request, ...)
```

### 2. HttpClient (HTTP 客户端)

**职责**: 标准 HTTP 请求封装

**特性**:
- 基于 `HttpURLConnection`
- 线程池管理 (4个工作线程)
- 主线程回调
- 超时控制

**核心方法**:
```java
void postAsync(String endpoint, JSONObject body, ResponseCallback callback)
String post(String endpoint, JSONObject body) throws Exception
```

### 3. EventApi (事件上报 API)

**职责**: TSP 事件上报接口

**端点**: `/biz/v5/event/vehicleEvent`

**请求格式**:
```json
{
  "event": "collision_detected",
  "params": "{\"alarmLevel\":2,\"videoUrl\":\"https://...\"}",
  "ts": 1704067200000
}
```

### 4. OssApi (OSS Token 获取)

**职责**: 获取阿里云 OSS 上传凭证

**端点**: `/biz/v5/authHub/token`

**请求格式**:
```json
{
  "appId": "com.didi.davinci.sentrymode",
  "policyType": "RW"
}
```

**响应格式**:
```json
{
  "code": 200,
  "data": {
    "accessKeyId": "STS.xxx",
    "accessKeySecret": "yyy",
    "securityToken": "zzz",
    "expiration": "2024-01-01T12:00:00Z"
  }
}
```

### 5. StreamApi (推流控制 API)

**职责**: 云端推流控制 (ICC 新增)

**端点**: `/biz/v5/stream/control`

**命令类型**:
- `START` - 开始推流
- `STOP` - 停止推流
- `PAUSE` - 暂停推流
- `RESUME` - 恢复推流

**请求格式**:
```json
{
  "command": "start",
  "streamUrl": "rtmp://stream.example.com/live/cam1",
  "quality": "1080p",
  "bitrate": 2000,
  "frameRate": 30
}
```

### 6. OssUploader (OSS 上传管理)

**职责**: 阿里云 OSS 文件上传

**特性**:
- 分片上传 (20MB/片)
- 多线程并发 (10个线程)
- 进度回调
- 主线程回调

**上传流程**:
```
1. 创建 OSS 客户端 (使用 STS Token)
2. 构建对象路径: vehicle/{VIN}/{localPath}
3. 分片上传 (MultipartUpload)
4. 返回 OSS URL
```

### 7. NetworkConfig (网络配置)

**职责**: 集中管理网络配置

**配置项**:
```java
// API 端点
ENDPOINT_EVENT_UPLOAD
ENDPOINT_OSS_TOKEN
ENDPOINT_STREAM_CONTROL

// OSS 配置
OSS_ENDPOINT = "https://oss-cn-hangzhou.aliyuncs.com"
OSS_BUCKET_NAME = "bjmarket"

// 超时配置
CONNECT_TIMEOUT = 15000ms
READ_TIMEOUT = 30000ms

// 重试配置
MAX_RETRY_COUNT = 3

// 上传配置
UPLOAD_THREAD_COUNT = 10
UPLOAD_PART_SIZE = 20MB
```

**环境切换**:
- 从系统属性 `persist.dd.release` 读取环境码
- 1 = DEV, 2 = PRE, 3 = PROD
- 自动映射到对应的 Base URL

### 8. Environment (环境枚举)

**职责**: 环境定义

```java
DEV(1, "https://xmart.deploy-test.xiaopeng.com")
PRE(2, "https://xmart.deploy-test.xiaopeng.com")
PROD(3, "https://xmart.xiaopeng.com")
```

## 数据流

### 事件上报流程

```mermaid
sequenceDiagram
    participant App as SentryService
    participant CA as CloudAdapter
    participant EA as EventApi
    participant HC as HttpClient
    participant TSP as TSP Server

    App->>CA: reportEvent(...)
    CA->>EA: reportEvent(...)
    EA->>HC: postAsync(endpoint, body, callback)
    HC->>TSP: HTTP POST
    TSP-->>HC: Response
    HC-->>EA: onSuccess(response)
    EA-->>CA: callback.onSuccess(...)
    CA-->>App: callback.onSuccess(...)
```

### OSS 上传流程

```mermaid
sequenceDiagram
    participant App as VideoManager
    participant CA as CloudAdapter
    participant OA as OssApi
    participant OU as OssUploader
    participant OSS as Aliyun OSS

    App->>CA: handleHighPriorityEvent(...)
    CA->>OA: getOssToken(...)
    OA-->>CA: OssToken
    CA->>OU: uploadFile(path, token, ...)
    OU->>OSS: MultipartUpload
    OSS-->>OU: Success
    OU-->>CA: onSuccess(ossUrl)
    CA->>CA: reportEvent(videoUrl=ossUrl)
```

### 推流控制流程

```mermaid
sequenceDiagram
    participant UI as MainActivity
    participant CA as CloudAdapter
    participant SA as StreamApi
    participant HC as HttpClient
    participant SS as Stream Server

    UI->>CA: startStream(url, quality, ...)
    CA->>SA: startStream(...)
    SA->>HC: postAsync(request, ...)
    HC->>SS: HTTP POST /stream/control
    SS-->>HC: {streamId: "xxx", status: "active"}
    HC-->>SA: onSuccess(response)
    SA-->>CA: callback.onSuccess(...)
    CA-->>UI: callback.onSuccess(...)
```

## 线程模型

```mermaid
graph LR
    subgraph "主线程"
        UI[UI Layer]
        Callback[Network Callbacks]
    end

    subgraph "工作线程池 (4 threads)"
        Worker1[HTTP Worker 1]
        Worker2[HTTP Worker 2]
        Worker3[HTTP Worker 3]
        Worker4[HTTP Worker 4]
    end

    subgraph "OSS 上传线程池 (10 threads)"
        OSS1[OSS Upload 1]
        OSS2[OSS Upload 2]
        OSS_N[OSS Upload 10]
    end

    UI -->|postAsync| Worker1
    UI -->|postAsync| Worker2
    Worker1 -.HTTP.-> Worker1
    Worker2 -.HTTP.-> Worker2
    Worker1 -->|mainHandler.post| Callback
    Worker2 -->|mainHandler.post| Callback

    UI -->|uploadFile| OSS1
    OSS1 -.OSS SDK.-> OSS1
    OSS1 -->|mainHandler.post| Callback

    style UI fill:#4CAF50,color:#fff
    style Callback fill:#4CAF50,color:#fff
    style Worker1 fill:#2196F3,color:#fff
    style Worker2 fill:#2196F3,color:#fff
    style OSS1 fill:#FF9800,color:#fff
```

## 错误处理

### HTTP 错误

```java
try {
    String response = httpClient.post(endpoint, body);
    // 处理成功
} catch (Exception e) {
    callback.onFailure("HTTP error: " + e.getMessage());
}
```

### OSS 上传错误

```java
@Override
public void onFailure(ClientException ce, ServiceException se) {
    String error = buildErrorMessage(ce, se);
    callback.onFailure(error);
}
```

### 重试策略

当前版本暂未实现自动重试,计划后续优化:
- HTTP 请求失败重试 (最多 3 次)
- 指数退避策略
- 网络状态监听

## 扩展性设计

### 添加新 API

1. 在 `api/` 创建新 API 类
2. 继承或使用 `HttpClient`
3. 定义数据模型在 `models/`
4. 在 `CloudAdapter` 添加门面方法

示例:
```java
// 1. 创建 LocationApi.java
public class LocationApi {
    private HttpClient httpClient;

    public void reportLocation(JSONObject body, ResponseCallback callback) {
        httpClient.postAsync("/biz/v5/location/report", body, callback);
    }
}

// 2. 添加到 CloudAdapter
public void reportLocation(double lat, double lng, ...) {
    locationApi.reportLocation(...);
}
```

### 支持新环境

在 `Environment` 枚举添加:
```java
STAGING(4, "https://xmart-staging.xiaopeng.com")
```

## 安全性

1. **HTTPS**: 所有请求使用 HTTPS
2. **Token 管理**: STS Token 临时凭证
3. **敏感信息**: 不在日志中打印密钥
4. **证书验证**: 默认系统证书链验证

## 性能优化

1. **连接复用**: HttpURLConnection 默认连接池
2. **线程池**: 固定大小避免线程爆炸
3. **分片上传**: 大文件分片并发上传
4. **回调优化**: 主线程回调避免上下文切换

## 监控指标

建议添加以下监控:
- 请求成功率
- 平均响应时间
- 上传成功率
- 上传速度
- 重试次数

## 总结

CloudAdapter 采用分层架构设计,具有以下特点:

1. **模块化**: 清晰的职责划分
2. **低耦合**: 最小化第三方依赖
3. **易测试**: 接口抽象便于 Mock
4. **可扩展**: 易于添加新功能
5. **ICC 合规**: 支持推流等新需求