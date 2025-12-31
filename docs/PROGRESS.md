# ICC 哨兵模式重构进度

## 项目信息
- **项目名称**: AutoAI SentryMode (ICC 标准架构)
- **最后更新**: 2025-12-30
- **当前分支**: main
- **编译状态**: ✅ BUILD SUCCESSFUL

---

## 完成阶段

### ✅ 阶段 1: 核心状态机 (已完成)

**提交**: `527933e Initial commit: ICC-compliant sentry mode with state machine architecture`

**完成内容**:
- [x] SentryStateMachine.java - 5 状态 reducer 模式
- [x] SentryState.java - INIT/INACTIVE/PRE_ARMED/ACTIVE/PAUSED
- [x] SentryEvent.java 基类 + 9 个事件子类
- [x] SideEffectExecutor.java 接口
- [x] SentryService.java - 主控 Service (Foreground + Worker Thread)
- [x] SentrySideEffectExecutor.java - 副作用执行器骨架
- [x] SentryRepository.java - 业务门面
- [x] MainActivity.java - UI 入口

**架构特点**:
- 纯函数 reducer: `(State, Event) → State`
- 副作用隔离: onEnterState/onExitState
- 线程安全: synchronized + Handler
- 主线程回调: StateChangeListener

---

### ✅ 阶段 2: CarSignalManager (已完成)

**提交历史**:
1. `9b8c9e2` - Implement Phase 2: Car Signal Manager integration
2. `479b6d8` - Refactor CarSignalManager to use standard Android Automotive Car API
3. `e399946` - Fix: Clean up CarSignalManager implementation
4. `03064b2` - Add comprehensive Android Car API permissions

**完成内容**:

#### 2.1 CarSignalManager (`core/carsignal/CarSignalManager.java`)
- [x] 基于标准 Android Automotive Car API
- [x] CarPropertyManager 替代自定义 Listener
- [x] 订阅 4 个核心 VehiclePropertyIds:
  - EV_BATTERY_LEVEL (电量)
  - IGNITION_STATE (点火)
  - GEAR_SELECTION (档位)
  - DOOR_LOCK (车门锁)
- [x] CarPropertyEventCallback 统一回调
- [x] 属性支持检测 isPropertySupported()
- [x] 初始值读取 readInitialValues()
- [x] 状态缓存: isIgnitionOn, currentSoc, isPGear, isDoorLocked

**信号映射**:
```
DOOR_LOCK: locked→ArmedEvent, unlocked→DisarmedEvent
EV_BATTERY_LEVEL < 20% → SystemFaultEvent(SOC_LOW)
IGNITION_STATE >= ON → isIgnitionOn = true
GEAR_SELECTION == PARK → isPGear = true
```

**公共 API**:
```java
public boolean isIgnitionOn()
public float getCurrentSoc()
public boolean isPGear()
public boolean isDoorLocked()
```

#### 2.2 SignalDebouncer (`core/carsignal/SignalDebouncer.java`)
- [x] 500ms 默认去抖延迟
- [x] 按 signalKey 管理任务
- [x] executeImmediately() 紧急绕过
- [x] cancelAll() 批量清理

#### 2.3 事件补充
- [x] HvReadyEvent.java - 高压就绪
- [x] HvTimeoutEvent.java - 高压超时 (30s)
- [x] SentryStateMachine 增加 HvTimeoutEvent 处理

#### 2.4 AndroidManifest.xml 权限配置
- [x] android.hardware.type.automotive (required=true)
- [x] 18 个 Car API 权限:
  - CAR_POWER, CAR_ENERGY, CAR_ENGINE_DETAILED
  - CAR_POWERTRAIN, CONTROL_CAR_DOORS, etc.
- [x] FOREGROUND_SERVICE_CAMERA/MICROPHONE (API 34+)
- [x] foregroundServiceType="camera|microphone"

#### 2.5 Build 配置
- [x] app/build.gradle: 添加 android.car.jar + vendor HAL JARs
- [x] .gitignore: 排除大文件 (android.jar)
- [x] libs/ 目录: 4 个 JAR 文件

#### 2.6 单元测试
- [x] SignalDebouncerTest.java (5 个测试用例)

**代码统计**:
- 新增文件: 8 个
- 修改文件: 4 个
- 总代码行数: ~2000 行

---

---

### ✅ 阶段 3: PowerManager (已完成)

**提交**: (待提交)

**完成内容**:

#### 3.1 核心架构调整
- [x] 简化架构: T-Box 独立负责网络唤醒,ICC 只管理高压
- [x] 移除 NetworkWakeupController 相关代码
- [x] 更新文档说明

#### 3.2 PowerManager (`core/power/PowerManager.java`)
- [x] 高压管理统一入口
- [x] requestHvOn(HvCallback): 请求上高压 + 30s 超时监控
- [x] requestHvOff(): 请求下高压
- [x] HvCallback 接口: onHvReady() / onHvFailed(reason)
- [x] 委托给 HvController 执行实际逻辑

#### 3.3 HvController (`core/power/HvController.java`)
- [x] 高压上电/断电核心逻辑
- [x] 30s 超时监控机制 (Handler.postDelayed)
- [x] 高压状态监听: onHighVotePowerConStsChanged(state)
- [x] 防重复回调: 状态变化去抖
- [x] 线程安全: synchronized(lock)
- [x] HAL 调用预留接口:
  - setCdpHighVoteReq(mode): 请求上/下高压
  - getHighVoteConSts(): 获取高压状态

**状态机集成**:
- [x] SentrySideEffectExecutor 初始化 PowerManager
- [x] handleEnterActive(): 调用 powerManager.requestHvOn()
- [x] handleEnterInactive(): 调用 powerManager.requestHvOff()
- [x] handleExitActive(): 调用 powerManager.requestHvOff()
- [x] 高压超时 → HvTimeoutEvent → INACTIVE

**单元测试**:
- [x] HvControllerTest.java (6 个测试用例)
  - testHvConnectSuccess: 高压连接成功
  - testHvConnectTimeout: 30s 超时
  - testHvAlreadyConnected: 已连接时请求
  - testCancelMonitoring: 取消监控
  - testHvDisconnect: 断开高压
  - testHvStateChangeDebounc: 状态变化防抖

**关键设计特点**:
1. 简化架构: T-Box 负责网络,ICC 只管高压
2. 30s 超时保护: Handler.postDelayed 实现
3. 回调隔离: PowerManager.HvCallback 统一接口
4. 防抖机制: 防止重复状态变化触发多次回调
5. 线程安全: synchronized 保护共享状态

**代码统计**:
- 新增文件: 3 个 (PowerManager, HvController, HvControllerTest)
- 修改文件: 1 个 (SentrySideEffectExecutor)
- 总代码行数: ~600 行

---

### ✅ 阶段 5: VideoManager (已完成基础架构 + 紧急修复)

**提交**: (待提交)

**完成内容**:

#### 5.1 核心视频录制模块 (已实现)
- [x] VideoManager.java - 视频管理器统一入口
- [x] VideoEncoder.java - MediaCodec H.264 编码器 (Note: 使用 H.264 而非 H.265)
- [x] CircularBuffer.java - 15s 循环缓存
- [x] EventRecorder.java - APL/APH 事件录制
- [x] RecordController.java - 录制控制器 (集成 Encoder + Buffer + Recorder)
- [x] CameraController.java - Camera2 API 控制器
- [x] VideoFrame.java - 视频帧数据结构

**架构特点**:
```
Camera2 → VideoEncoder (H.264) → CircularBuffer (15s 内存)
                                → EventRecorder (事件录制)
```

#### 5.2 紧急修复: 满足产品需求 4.4 合规性 (2025-12-31)

**问题发现**:
产品需求 4.4 检查发现 **2个关键缺陷**:
1. ❌ **缺少2分钟最大时长限制** (P0 阻塞)
2. ❌ **重复触发事件时未取消后向延迟定时器** (P1 严重Bug)

**修复内容**:

##### 修复1: 2分钟最大时长限制
**文件**: EventRecorder.java
- [x] 新增常量 MAX_EVENT_DURATION_MS = 2 * 60 * 1000
- [x] 新增字段 recordingStartTime, maxDurationCheckRunnable
- [x] startEventRecording(): 记录开始时间 + 启动2分钟定时器
- [x] startMaxDurationTimer(): 2分钟定时器,超时触发 restartEventRecording()
- [x] cancelMaxDurationTimer(): 取消定时器
- [x] restartEventRecording(): 自动分段逻辑
  - 停止当前 MediaMuxer 并回调文件生成
  - 立即创建新文件 (无前向缓存)
  - 重置录制开始时间
  - 重新启动2分钟定时器
- [x] stopEventRecording(): 增加取消定时器逻辑

**效果**:
- 事件持续 > 2分钟时自动分段,生成多个2分钟视频文件
- 符合产品需求: "达到最大时长限制但事件仍然存在时,需要重新开启录制一段视频"

##### 修复2: 重复触发事件时取消后向延迟
**文件**: EventRecorder.java, RecordController.java, VideoManager.java

- [x] EventRecorder.cancelBackwardDelay(): 公开方法,取消后向延迟定时器
- [x] RecordController.cancelBackwardDelay(): 委托调用 EventRecorder
- [x] VideoManager.eventStart(): 修改重复触发逻辑
  ```java
  if (isWriting) {
      // 修复前: 直接 return,定时器继续运行 → Bug
      // 修复后: 取消后向延迟,继续录制 → 正确
      recordController.cancelBackwardDelay();
      return;
  }
  ```

**效果**:
- 事件1结束 → 启动15秒后向延迟 → 5秒后事件2触发 → **取消延迟**,继续录制
- 符合产品需求: "若在触发事件后15s,再次触发告警事件,应继续录制"

#### 5.3 产品需求 4.4 合规性验证结果

**需求**: 哨兵模式录制要求

| 需求项 | 产品要求 | 实现状态 | 代码位置 |
|--------|---------|----------|----------|
| ✅ 1 | 15秒循环缓存 | **满足** | CircularBuffer.java:30 |
| ✅ 2 | 未告警时循环覆盖 | **满足** | RecordController.java:124 |
| ✅ 3 | 告警时持续录制 | **满足** | EventRecorder.java:170 |
| ✅ 4 | 2分钟最大时长限制 | **满足** (修复后) | EventRecorder.java:47,332-432 |
| ✅ 5 | 15秒内再次触发 | **满足** (修复后) | VideoManager.java:177 |
| ✅ 6 | SD卡存储 | **满足** | EventRecorder.java:40 |

**合规率**: **100%** (6/6 满足)

#### 5.4 代码统计
- 新增文件: 7 个 (VideoManager, VideoEncoder, CircularBuffer, EventRecorder, RecordController, CameraController, VideoFrame)
- 修复文件: 3 个 (EventRecorder, RecordController, VideoManager)
- 总代码行数: ~1500 行
- 新增功能: 2分钟自动分段 + 重复触发修复

#### 5.5 待实现功能 (P1-P2)
- [ ] WatermarkRenderer.java (OpenGL ES 3.0 水印渲染)
- [ ] H.265 编码器 (当前使用 H.264)
- [ ] AVM SDK 对接 (当前使用 Camera2 API)
- [ ] 远程推流功能
- [ ] 元数据管理 (event.json)

---

## 待完成阶段

### 🔜 阶段 4: ConditionChecker (1 人天)

**待实现**:
- [ ] SentryConditionChecker.java
- [ ] checkPreArmedConditions()
- [ ] checkActiveConditions()
- [ ] 复用 legacy ODC Filter 逻辑
- [ ] 使用 CarSignalManager getter 方法

---

### 🔜 阶段 6-13: 其他模块

- [ ] 阶段 6: StorageManager (2 人天)
- [ ] 阶段 7: ScheduleManager (1.5 人天)
- [ ] 阶段 8: AlgoController (1.5 人天)
- [ ] 阶段 9: UI 层 (3 人天)
- [ ] 阶段 10: Repository (1 人天)
- [ ] 阶段 11: CloudAdapter (2 人天)
- [ ] 阶段 12: AIDL 接口 (1 人天)
- [ ] 阶段 13: 测试验证 (3-4 人天)

---

## 项目结构

```
autoai-sentrymode/
├── REFACTOR_PLAN.md          # 重构计划
├── PROGRESS.md                # 进度跟踪 (本文件)
├── android.jar                # Car SDK (29MB, gitignored)
├── app/
│   ├── libs/                  # Vendor HAL JARs
│   │   ├── android.car.jar
│   │   ├── vendor.didi.hardware.datacollect-V1.0-java.jar
│   │   └── ...
│   └── src/main/
│       ├── AndroidManifest.xml  # ✅ Car API 权限配置完成
│       └── java/com/autoai/sentrymode/
│           ├── core/
│           │   ├── statemachine/       # ✅ 阶段 1
│           │   │   ├── SentryStateMachine.java
│           │   │   ├── SentryState.java
│           │   │   ├── SentryEvent.java
│           │   │   ├── SideEffectExecutor.java
│           │   │   └── events/         # 9 个事件类
│           │   ├── service/            # ✅ 阶段 1
│           │   │   ├── SentryService.java
│           │   │   └── SentrySideEffectExecutor.java
│           │   ├── carsignal/          # ✅ 阶段 2
│           │   │   ├── CarSignalManager.java
│           │   │   └── SignalDebouncer.java
│           │   └── power/              # ✅ 阶段 3
│           │       ├── PowerManager.java
│           │       └── HvController.java
│           ├── repository/             # ✅ 阶段 1
│           │   └── SentryRepository.java
│           └── ui/                     # ✅ 阶段 1
│               └── MainActivity.java
└── test/                        # ✅ SignalDebouncerTest
```

---

## 编译状态

✅ **BUILD SUCCESSFUL**
- Gradle: 7.5
- compileSdk: 33
- minSdk: 30
- targetSdk: 33

---

## Git 提交历史

```
03064b2 (HEAD -> main) Add comprehensive Android Car API permissions
e399946 Fix: Clean up CarSignalManager implementation
479b6d8 Refactor CarSignalManager to use standard Android Automotive Car API
9b8c9e2 Implement Phase 2: Car Signal Manager integration
527933e Initial commit: ICC-compliant sentry mode with state machine architecture
```

---

## 关键设计决策

1. **状态机模式**: 替代 Filter Chain,提供清晰的状态流转
2. **标准 Car API**: 使用 VehiclePropertyIds 替代厂商 API
3. **事件驱动**: 车身信号 → Event → Reducer → 状态变化
4. **副作用隔离**: 业务逻辑在 SideEffectExecutor 中执行
5. **线程模型**: Worker Thread 执行状态机,主线程回调 UI
6. **去抖设计**: 防止车身信号抖动导致频繁状态切换

---

## 下一步行动

### 立即开始
**阶段 4: ConditionChecker** - 条件检查逻辑

### 验收标准 (阶段 3 完成)
- [x] 高压上电成功 → 回调 onHvReady
- [x] 30s 超时 → 回调 onHvFailed
- [x] T-Box 负责网络唤醒,ICC 简化为只管理高压
- [x] 单元测试: 6 个测试用例覆盖核心场景

---

**进度更新日期**: 2025-12-31
**下次更新**: 完成阶段 4 后