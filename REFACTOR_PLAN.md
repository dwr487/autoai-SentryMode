# ICC 哨兵模式重构实施计划

## 文档信息
- **创建日期**: 2025-12-30
- **项目**: AutoAI SentryMode (ICC 标准架构)
- **参考文档**: sentrymode/ARCHITECTURE_REFACTOR_DESIGN.md
- **当前状态**: ✅ 状态机核心已完成

---

## 1. 项目概览

### 1.1 重构目标
将现有 Mona SentryMode (Filter Chain 模式) 重构为 ICC 标准架构 (State Machine 模式)

### 1.2 核心差异
| 维度 | Legacy (sentrymode) | Target (autoai-sentrymode) |
|------|---------------------|----------------------------|
| **架构模式** | Filter Chain (隐式状态) | State Machine (显式状态) |
| **状态数量** | 4 个 (STOP/PAUSE/RESUME/START) | 5 个 (INIT/INACTIVE/PRE_ARMED/ACTIVE/PAUSED) |
| **控制流** | Remote/Local 分支 | 统一事件驱动 |
| **视频模块** | 空实现 | 完整实现 (水印/编码/缓存) |
| **设防延时** | ❌ 无 | ✅ 60s PRE_ARMED 状态 |

---

## 2. 实施阶段

### 阶段 1: 核心状态机 [✅ 已完成]

**目标**: 建立状态机基础架构

#### 1.1 状态机核心 ✅
- [x] `SentryState.java` - 5 状态枚举定义
- [x] `SentryEvent.java` - 事件基类
- [x] `SentryStateMachine.java` - 状态机核心
- [x] `SideEffectExecutor.java` - 副作用接口

#### 1.2 事件模型 ✅
- [x] `InitDoneEvent` - 初始化完成
- [x] `ArmedEvent` - 锁车设防
- [x] `DisarmedEvent` - 解防 (含点火状态)
- [x] `UserStartEvent` - 用户启动 (区分 local/remote)
- [x] `UserStopEvent` - 用户停止
- [x] `PreArmedTimeoutEvent` - 60s 延时超时
- [x] `PauseTimeoutEvent` - 15min 暂停超时
- [x] `RiskDetectedEvent` - 风险检测 (APL/APH)
- [x] `SystemFaultEvent` - 系统故障 (OTA/SOC/存储)

#### 1.3 服务层 ✅
- [x] `SentryService.java` - 主控服务
- [x] `SentrySideEffectExecutor.java` - 副作用执行器 (骨架)

**完成度**: 100% (基础框架)
**待补充**: SideEffectExecutor 中的业务逻辑实现

---

### 阶段 2: 车身信号集成 [🔜 下一步]

**目标**: 对接 Car Service,订阅关键信号

#### 2.1 CarSignalManager 开发
**文件**: `core/carsignal/CarSignalManager.java`

**职责**:
1. 订阅 CAN 信号 (设防/解防/点火/SOC/P档)
2. 信号去抖和过滤
3. 转换为状态机事件

**复用现有代码**:
```
sentrymode/app/src/main/java/com/didi/davinci/sentrymode/event/
├── CarBizServiceManager.java         # ✅ 复用框架
├── OnLockStatusListener.java         # → 设防/解防监听
├── OnPowerListener.java              # → SOC 监听
└── OnCarModeChangeListener.java      # → 车模式监听
```

**实现要点**:
```java
public class CarSignalManager {
    private final SentryService sentryService;
    private Car car;

    // 订阅信号
    public void subscribeSignals() {
        subscribeAntiTheftSignal();  // 设防/解防
        subscribeSocSignal();         // 电量
        subscribeIgnitionSignal();    // 点火
        subscribeGearSignal();        // P档
    }

    // 信号转事件
    private void onAntiTheftChanged(int status) {
        SentryEvent event = (status == ARMED)
            ? new ArmedEvent()
            : new DisarmedEvent(isIgnitionOn());
        sentryService.dispatchEvent(event);
    }
}
```

#### 2.2 信号去抖
**文件**: `core/carsignal/SignalDebouncer.java`

**目的**: 防止信号抖动导致频繁状态切换

```java
public class SignalDebouncer {
    private static final long DEBOUNCE_DELAY = 500; // 500ms

    public void debounce(String signalKey, Runnable action) {
        cancelPending(signalKey);
        handler.postDelayed(() -> {
            action.run();
            markExecuted(signalKey);
        }, DEBOUNCE_DELAY);
    }
}
```

**输出**:
- [ ] `CarSignalManager.java`
- [ ] `SignalDebouncer.java`
- [ ] 单元测试

**工作量**: 2 人天

---

### 阶段 3: 电源管理模块 [待开始]

**目标**: 实现高压控制、网络唤醒/休眠

#### 3.1 PowerManager 开发
**文件**: `core/power/PowerManager.java`

**职责**:
1. 高压上电/断电 (CDP 高压投票)
2. 网络唤醒/休眠
3. 超时监控 (30s HV 超时)

**复用现有 Filter 逻辑**:
```
sentrymode/app/src/main/java/com/didi/davinci/sentrymode/biz/filter/
├── remote/on/
│   ├── RHighVoteConFilter.java       # → requestHvOn()
│   └── RNetWorkWakeUpFilter.java     # → wakeupNetwork()
└── remote/off/
    ├── RHighVoteDisConFilter.java    # → requestHvOff()
    └── RNetWorkHibernateFilter.java  # → hibernateNetwork()
```

**接口设计**:
```java
public class PowerManager {
    public interface HvCallback {
        void onHvReady();
        void onHvFailed(String reason);
    }

    // 上高压 (异步)
    public void requestHvOn(HvCallback callback) {
        boolean result = SentryUtil.setCdpHighVoteReq(REQ_CONNECT);
        if (result) {
            monitorHvStatus(callback, HV_TIMEOUT);
        } else {
            callback.onHvFailed("Request failed");
        }
    }

    // 下高压 (同步)
    public void requestHvOff() {
        SentryUtil.setCdpHighVoteReq(REQ_DISCONNECT);
    }

    // 网络控制
    public void wakeupNetwork() { /* 复用 RNetWorkWakeUpFilter */ }
    public void hibernateNetwork() { /* 复用 RNetWorkHibernateFilter */ }
}
```

#### 3.2 HvTimeoutEvent 处理
在 `SentrySideEffectExecutor.handleEnterActive()` 中启动 30s 定时器:
```java
private void handleEnterActive() {
    powerManager.requestHvOn(new HvCallback() {
        @Override
        public void onHvReady() {
            startVideoAndAlgo();
        }

        @Override
        public void onHvFailed(String reason) {
            stateMachine.handleEvent(new HvTimeoutEvent());
        }
    });
}
```

**输出**:
- [ ] `PowerManager.java`
- [ ] `HvController.java`
- [ ] `HvTimeoutEvent.java` (补充)
- [ ] 集成测试

**工作量**: 2 人天

---

### 阶段 4: 条件检查器 [待开始]

**目标**: 实现 PRE_ARMED 和 ACTIVE 的条件检查

#### 4.1 ConditionChecker 实现
**文件**: `core/service/SentryConditionChecker.java`

**职责**: 封装所有前置条件判断逻辑

**复用现有 Filter**:
```
sentrymode/app/src/main/java/com/didi/davinci/sentrymode/biz/filter/
├── remote/on/ROdcFilter.java         # → ODC 条件检查
├── local/on/LOdcFilter.java          # → ODC 条件检查
```

**实现**:
```java
public class SentryConditionChecker implements SideEffectExecutor.ConditionChecker {

    @Override
    public boolean checkPreArmedConditions() {
        return checkOdcConditions()       // 电源/里程/车模式
            && checkStorageSpace()        // 存储空间
            && !checkOtaRunning();        // OTA 未运行
    }

    @Override
    public boolean checkActiveConditions() {
        return checkPreArmedConditions()
            && checkSOC()                 // 电量 >= 20%
            && checkPGear()               // P 档
            && !checkSensitiveRegion();   // 非敏感区域
    }

    private boolean checkOdcConditions() {
        // 复用 ROdcFilter/LOdcFilter 逻辑
        return checkPowerMode()
            && checkMileage()
            && checkCarMode();
    }
}
```

**输出**:
- [ ] `SentryConditionChecker.java`
- [ ] 单元测试 (Mock 车身信号)

**工作量**: 1 人天

---

### 阶段 5: 视频模块 (核心) [待开始]

**目标**: 全新开发完整视频录制模块

#### 5.1 模块架构
```
core/video/
├── VideoManager.java                 # 视频管理器 (对外接口)
├── watermark/
│   ├── WatermarkRenderer.java        # OpenGL 水印渲染
│   └── WatermarkConfig.java          # 水印配置
├── encoder/
│   ├── VideoEncoder.java             # MediaCodec H.265 编码
│   └── EncoderConfig.java            # 编码配置
├── buffer/
│   ├── CircularBuffer.java           # 15s 循环缓存
│   └── FrameBuffer.java              # 帧缓冲
├── recorder/
│   ├── EventRecorder.java            # 事件录制 (APL/APH)
│   └── RecordSession.java            # 录制会话
└── stream/
    └── StreamController.java         # 远程推流
```

#### 5.2 VideoManager 接口设计
```java
public class VideoManager {
    public interface VideoCallback {
        void onRecordingStarted();
        void onRecordingError(String error);
        void onEventRecorded(String eventId, File videoFile);
    }

    // 启动录制 (循环录制模式)
    public void startRecording(VideoCallback callback);

    // 停止录制
    public void stopRecording();

    // 触发事件录制 (APL/APH)
    public void recordEvent(RiskDetectedEvent event);

    // 远程推流
    public void startStreaming(String streamUrl);
}
```

#### 5.3 子模块详细设计

##### 5.3.1 WatermarkRenderer (OpenGL)
**技术栈**: OpenGL ES 3.0 + SurfaceTexture

**职责**:
- 接收 AVM SDK 原始帧
- GPU 叠加水印 (时间/GPS/速度)
- 输出到 MediaCodec

**参考实现**:
```java
public class WatermarkRenderer {
    private EGLContext eglContext;
    private int textureId;

    public void render(byte[] yuvData, WatermarkConfig config) {
        // 1. YUV → Texture
        uploadTexture(yuvData);

        // 2. 渲染水印 (Shader)
        renderWatermark(config);

        // 3. 输出到 MediaCodec InputSurface
        swapBuffers();
    }
}
```

##### 5.3.2 CircularBuffer (循环缓存)
**需求**: 始终保留最近 15 秒视频

**实现**:
```java
public class CircularBuffer {
    private static final int BUFFER_SIZE_SEC = 15;
    private final Queue<FrameBuffer> bufferQueue;

    public void addFrame(FrameBuffer frame) {
        if (getDuration() >= BUFFER_SIZE_SEC) {
            bufferQueue.poll(); // 淘汰最老帧
        }
        bufferQueue.offer(frame);
    }

    // 触发事件时导出缓存
    public List<FrameBuffer> exportBuffer() {
        return new ArrayList<>(bufferQueue);
    }
}
```

##### 5.3.3 EventRecorder (事件录制)
**需求**:
- APL (低风险): 15s 前 + 事件发生后 5s
- APH (高风险): 15s 前 + 事件发生后 30s

**实现**:
```java
public class EventRecorder {
    public void recordEvent(RiskDetectedEvent event) {
        // 1. 导出 CircularBuffer (15s 前)
        List<FrameBuffer> preBuffer = circularBuffer.exportBuffer();

        // 2. 继续录制后续时长
        int postDuration = (event.getLevel() == APL) ? 5 : 30;
        recordPostEvent(preBuffer, postDuration, event.getEventId());
    }
}
```

#### 5.4 AVM SDK 对接
**文件**: `adapter/AvmAdapter.java`

**职责**: 封装 AVM SDK 调用,提供统一接口

```java
public class AvmAdapter {
    public interface FrameListener {
        void onFrameAvailable(byte[] yuvData, long timestamp);
    }

    public void startCapture(FrameListener listener) {
        // 调用 AVM SDK API
        avmSdk.startPreview(new AvmCallback() {
            @Override
            public void onFrame(AvmFrame frame) {
                listener.onFrameAvailable(frame.getData(), frame.getTimestamp());
            }
        });
    }
}
```

**输出**:
- [ ] `VideoManager.java`
- [ ] `WatermarkRenderer.java`
- [ ] `VideoEncoder.java`
- [ ] `CircularBuffer.java`
- [ ] `EventRecorder.java`
- [ ] `AvmAdapter.java`
- [ ] 集成测试

**工作量**: 8-10 人天 (最复杂模块)

---

### 阶段 6: 存储管理模块 [待开始]

**目标**: 磁盘空间管理、配额控制、LRU 回收

#### 6.1 StorageManager 设计
**文件**: `core/storage/StorageManager.java`

**职责**:
1. 检查可用空间
2. 配额管理 (最大占用 XX GB)
3. LRU 文件回收
4. 元数据索引

**实现**:
```java
public class StorageManager {
    private static final long MAX_QUOTA_BYTES = 10L * 1024 * 1024 * 1024; // 10GB

    public boolean checkSpace(long requiredBytes) {
        long available = getAvailableSpace();
        long used = getUsedSpace();

        if (available < requiredBytes) {
            recycleOldFiles(requiredBytes - available);
        }

        return getAvailableSpace() >= requiredBytes;
    }

    private void recycleOldFiles(long targetBytes) {
        // LRU 策略删除旧文件
        List<VideoFile> files = getSortedFilesByAccessTime();
        long recycled = 0;

        for (VideoFile file : files) {
            if (recycled >= targetBytes) break;
            file.delete();
            recycled += file.getSize();
        }
    }
}
```

**输出**:
- [ ] `StorageManager.java`
- [ ] `QuotaManager.java`
- [ ] `FileRecycler.java`
- [ ] 单元测试

**工作量**: 2 人天

---

### 阶段 7: 定时预约模块 [待开始]

**目标**: 支持用户预约启动哨兵模式

#### 7.1 ScheduleManager 设计
**文件**: `core/schedule/ScheduleManager.java`

**职责**:
1. 预约配置存储
2. AlarmManager 定时唤醒
3. 到期触发 `UserStartEvent`

**实现**:
```java
public class ScheduleManager {
    public void setSchedule(ScheduleConfig config) {
        // 1. 保存配置
        saveSchedule(config);

        // 2. 设置 AlarmManager
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            config.getStartTime(),
            createWakeupIntent()
        );
    }

    public void onScheduleTriggered() {
        sentryService.dispatchEvent(new UserStartEvent(false));
    }
}
```

**输出**:
- [ ] `ScheduleManager.java`
- [ ] `ScheduleConfig.java`
- [ ] `WakeupController.java`

**工作量**: 1.5 人天

---

### 阶段 8: 算法集成 [待开始]

**目标**: 对接算法 SDK,接收风险检测事件

#### 8.1 AlgoController 设计
**文件**: `core/algo/AlgoController.java`

**职责**:
1. 启动/停止算法 SDK
2. 监听风险事件 (APL/APH)
3. 转换为 `RiskDetectedEvent`

**实现**:
```java
public class AlgoController {
    private AlgoAdapter algoAdapter;

    public void start() {
        algoAdapter.startDetection(new AlgoEventListener() {
            @Override
            public void onRiskDetected(AlgoRisk risk) {
                RiskLevel level = (risk.getScore() > 0.8)
                    ? RiskLevel.HIGH
                    : RiskLevel.LOW;

                RiskDetectedEvent event = new RiskDetectedEvent(
                    level,
                    risk.getType(),
                    risk.getEventId()
                );

                sentryService.dispatchEvent(event);
            }
        });
    }
}
```

#### 8.2 AlgoAdapter (SDK 适配层)
**文件**: `adapter/AlgoAdapter.java`

**职责**: 隔离算法 SDK 具体实现

**输出**:
- [ ] `AlgoController.java`
- [ ] `AlgoAdapter.java`
- [ ] `AlgoEventListener.java`

**工作量**: 1.5 人天

---

### 阶段 9: UI 层开发 [待开始]

**目标**: 车机主界面 + ViewModel

#### 9.1 SentryViewModel
**文件**: `ui/viewmodel/SentryViewModel.java`

**职责**:
1. 订阅状态机状态变化
2. 转换为 UI 状态
3. 处理用户操作

**实现**:
```java
public class SentryViewModel extends ViewModel {
    private final MutableLiveData<SentryUiState> uiState = new MutableLiveData<>();
    private final SentryRepository repository;

    public void startSentry(boolean isRemote) {
        repository.startSentry(isRemote);
    }

    public void stopSentry(boolean isRemote) {
        repository.stopSentry(isRemote);
    }

    // 监听状态变化
    private void observeStateChanges() {
        repository.observeState().observe(this, state -> {
            uiState.postValue(mapToUiState(state));
        });
    }
}
```

#### 9.2 SentryMainActivity
**文件**: `ui/activity/SentryMainActivity.java`

**复用**:
- ✅ 保留 `SentryWarningActivity.java` (报警界面)
- ✅ 保留 `AlarmActivity.java` (告警入口)

**输出**:
- [ ] `SentryViewModel.java`
- [ ] `SentryMainActivity.java`
- [ ] `SentrySettingFragment.java`
- [ ] 布局文件

**工作量**: 3 人天

---

### 阶段 10: Repository 层 [待开始]

**目标**: 业务编排层,连接 ViewModel 和 Service

#### 10.1 SentryRepository 实现
**文件**: `repository/SentryRepository.java`

**职责**:
1. 封装 Service 操作
2. 提供 LiveData 状态订阅
3. 编排多模块协作

**实现**:
```java
public class SentryRepository {
    private final SentryService service;
    private final MutableLiveData<SentryState> stateLiveData = new MutableLiveData<>();

    public void startSentry(boolean isRemote) {
        Intent intent = new Intent(context, SentryService.class);
        intent.putExtra(SentryService.EXTRA_COMMAND, SentryService.CMD_START);
        intent.putExtra(SentryService.EXTRA_SOURCE,
            isRemote ? SentryService.SOURCE_REMOTE : SentryService.SOURCE_LOCAL);
        context.startService(intent);
    }

    public LiveData<SentryState> observeState() {
        return stateLiveData;
    }
}
```

**输出**:
- [ ] `SentryRepository.java`

**工作量**: 1 人天

---

### 阶段 11: 云端集成 [待开始]

**目标**: 视频上传、元数据同步、远程推流

#### 11.1 CloudAdapter 增强
**文件**: `net/CloudAdapter.java`

**复用**:
```
sentrymode/app/src/main/java/com/didi/davinci/sentrymode/net/
├── NetWorkHelper.java                # ✅ 复用
└── EnvironmentManager.java           # ✅ 复用
```

**扩展功能**:
```java
public class CloudAdapter {
    // 上传视频 (OSS)
    public void uploadVideo(File videoFile, UploadCallback callback);

    // 同步元数据
    public void syncMetadata(VideoMetadata metadata);

    // 远程推流
    public void startStreaming(String streamUrl, StreamCallback callback);
}
```

**输出**:
- [ ] `CloudAdapter.java` (增强)
- [ ] `StreamCallback.java`

**工作量**: 2 人天

---

### 阶段 12: AIDL 接口更新 [待开始]

**目标**: 对外暴露状态查询接口

#### 12.1 ISentryModeMgr 重构
**文件**: `aidl/ISentryModeMgr.aidl`

**复用**:
```
sentrymode/ipc-sentrymode/src/main/aidl/
└── ISentryModeMgr.aidl                # ✅ 保留框架
```

**接口更新**:
```aidl
interface ISentryModeMgr {
    // 获取当前状态 (0x0-0x4)
    int getCurrentState();

    // 注册状态监听
    void registerListener(OnChangeListener listener);

    // 启动/停止 (兼容远程调用)
    boolean startSentry(boolean isRemote);
    boolean stopSentry(boolean isRemote);
}
```

**输出**:
- [ ] `ISentryModeMgr.aidl` (更新)
- [ ] `SentryBinder.java`

**工作量**: 1 人天

---

### 阶段 13: 测试与验证 [待开始]

#### 13.1 单元测试
- [ ] `SentryStateMachineTest` - 状态流转测试
- [ ] `SideEffectExecutorTest` - 副作用测试
- [ ] `ConditionCheckerTest` - 条件检查测试
- [ ] `CircularBufferTest` - 循环缓存测试

#### 13.2 集成测试
- [ ] 车身信号 → 状态机事件
- [ ] 视频录制完整流程
- [ ] 远程/本地控制流程
- [ ] 异常恢复测试 (OTA/低电量/存储满)

#### 13.3 性能测试
- [ ] CPU 占用率
- [ ] 内存占用
- [ ] 视频编码性能
- [ ] 磁盘 I/O

**工作量**: 3-4 人天

---

## 3. 工作量汇总

| 阶段 | 模块 | 工作量 (人天) | 优先级 |
|------|------|---------------|--------|
| 1 | ✅ 核心状态机 | 0 (已完成) | P0 |
| 2 | 车身信号集成 | 2 | P0 |
| 3 | 电源管理 | 2 | P0 |
| 4 | 条件检查器 | 1 | P0 |
| 5 | 视频模块 | 8-10 | P0 |
| 6 | 存储管理 | 2 | P1 |
| 7 | 定时预约 | 1.5 | P1 |
| 8 | 算法集成 | 1.5 | P0 |
| 9 | UI 层 | 3 | P1 |
| 10 | Repository | 1 | P1 |
| 11 | 云端集成 | 2 | P1 |
| 12 | AIDL 接口 | 1 | P2 |
| 13 | 测试验证 | 3-4 | P0 |

**总计**: 27-30 人天

---

## 4. 下一步行动

### 立即开始 (P0 - 核心功能)
1. **阶段 2: CarSignalManager** - 车身信号集成
2. **阶段 3: PowerManager** - 高压控制
3. **阶段 4: ConditionChecker** - 条件检查

### 并行开发 (可独立进行)
- **阶段 5: VideoManager** - 视频模块 (最复杂,需专人)
- **阶段 8: AlgoController** - 算法集成

### 后续集成
- UI 层 → Repository → 云端集成

---

## 5. 风险与缓解

### 5.1 技术风险
| 风险 | 影响 | 缓解措施 |
|------|------|---------|
| AVM SDK 对接困难 | 视频录制无法启动 | 提前验证 SDK API,准备 Mock 数据 |
| OpenGL 水印性能问题 | CPU/GPU 占用过高 | 使用 GPU Shader 优化,降低分辨率 |
| 循环缓存内存占用 | OOM 风险 | 使用 Native Buffer,限制缓存大小 |

### 5.2 进度风险
| 风险 | 影响 | 缓解措施 |
|------|------|---------|
| 视频模块开发周期长 | 延期交付 | 分阶段实现:先录制后水印 |
| Car Service 信号不稳定 | 状态机触发异常 | 信号去抖 + 容错处理 |

---

## 6. 验收标准

### 6.1 功能完整性
- [ ] 5 个状态流转正确 (INIT → INACTIVE → PRE_ARMED → ACTIVE → PAUSED)
- [ ] 远程/本地控制均可正常启动/停止
- [ ] 设防延时 60s 生效
- [ ] 视频录制支持 APL/APH 事件
- [ ] 循环缓存保留 15s
- [ ] 异常事件 (OTA/低电量) 正确退出

### 6.2 性能指标
- [ ] CPU 占用 < 15% (录制时)
- [ ] 内存占用 < 200MB
- [ ] 视频编码帧率 >= 25fps
- [ ] 状态切换延迟 < 100ms

### 6.3 代码质量
- [ ] 单元测试覆盖率 >= 70%
- [ ] 无内存泄漏 (LeakCanary 验证)
- [ ] 无 ANR/Crash

---

## 7. 参考文档

- **架构设计**: `sentrymode/ARCHITECTURE_REFACTOR_DESIGN.md`
- **迁移评估**: `sentrymode/ICC_MIGRATION_ASSESSMENT.md`
- **需求文档**: ICC 哨兵模式技术需求文档 (外部)
- **遗留代码**: `sentrymode/` 目录

---

**计划制定完成,等待执行指令...**