# 哨兵模式视频录制测试指南

## 文档信息
- **创建日期**: 2025-12-31
- **测试范围**: 产品需求 4.4 - 视频录制合规性
- **修复缺陷**: P0 2分钟时长限制 + P1 重复触发Bug

---

## 测试环境准备

### 1. 单元测试环境 (本地运行)

**依赖配置** (`app/build.gradle`):
```gradle
dependencies {
    // 单元测试依赖
    testImplementation 'junit:junit:4.13.2'
    testImplementation 'org.robolectric:robolectric:4.9'
    testImplementation 'org.mockito:mockito-core:4.8.0'
    testImplementation 'androidx.test:core:1.5.0'
}
```

**运行命令**:
```bash
cd autoai-sentrymode

# 运行所有测试
./gradlew test

# 运行 EventRecorder 测试
./gradlew test --tests EventRecorderTest

# 运行 VideoManager 集成测试
./gradlew test --tests VideoManagerIntegrationTest

# 生成测试报告
./gradlew test --info
# 报告位置: app/build/reports/tests/testDebugUnitTest/index.html
```

---

### 2. 设备测试环境 (真机/模拟器)

由于视频录制需要真实硬件支持,完整功能测试需要在设备上运行。

**设备要求**:
- Android Automotive OS 设备 (API 30+)
- 支持 Camera2 API
- 至少 2GB 可用存储空间
- 连接 adb

**安装测试应用**:
```bash
# 编译 Debug APK
./gradlew assembleDebug

# 安装到设备
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 查看日志
adb logcat | grep -E "(EventRecorder|VideoManager|RecordController)"
```

---

## 测试用例清单

### ✅ 单元测试 (EventRecorderTest.java)

#### 测试1: 2分钟最大时长自动分段
- **测试方法**: `testMaxDurationAutoSegment()`
- **场景**: 事件持续超过2分钟
- **验证点**:
  - 2分钟后自动生成第一个文件
  - 立即开启第二个文件录制
  - 定时器重置,继续监控

**预期输出**:
```
========== 测试1: 2分钟最大时长自动分段 ==========
文件生成 #1: /sdcard/SentryMode/20250101_120000/APH_L2_20250101_120000_BACK.mp4
文件生成 #2: /sdcard/SentryMode/20250101_120200/APH_L2_20250101_120200_BACK.mp4
✅ 测试通过: 自动分段成功,生成 2 个文件
```

---

#### 测试2: 取消后向延迟定时器
- **测试方法**: `testCancelBackwardDelay()`
- **场景**: 事件结束后15秒内再次触发
- **验证点**:
  - 事件结束启动15秒后向延迟
  - 5秒后取消定时器
  - 推进15秒不触发文件生成
  - 仍在录制状态

**预期输出**:
```
========== 测试2: 取消后向延迟定时器 ==========
事件进行中... (10秒)
事件结束,启动15秒后向延迟
后向延迟进行中... (5秒)
⚠️ 取消后向延迟定时器 (模拟新事件触发)
推进15秒... (验证定时器是否被取消)
✅ 测试通过: 后向延迟定时器成功取消
```

---

#### 测试3: 正常事件录制流程
- **测试方法**: `testNormalEventRecording()`
- **场景**: 事件持续30秒,正常结束
- **验证点**:
  - 事件进行30秒
  - 事件结束启动15秒后向延迟
  - 15秒后生成文件
  - 停止录制

---

#### 测试4: 事件录制期间手动停止
- **测试方法**: `testManualStopDuringRecording()`
- **场景**: 事件进行中手动停止
- **验证点**:
  - 立即生成文件
  - 取消所有定时器
  - 停止录制

---

#### 测试5: 2分钟定时器在停止时正确取消
- **测试方法**: `testMaxDurationTimerCanceledOnStop()`
- **场景**: 事件进行1分钟后手动停止
- **验证点**:
  - 只生成1个文件
  - 2分钟定时器被取消
  - 不触发分段

---

#### 测试6: 连续多次分段 (5分钟事件)
- **测试方法**: `testMultipleSegments()`
- **场景**: 事件持续5分钟
- **验证点**:
  - 生成3个分段文件
  - 第1段: 2分钟
  - 第2段: 2分钟
  - 第3段: 1分钟

**预期输出**:
```
========== 测试6: 连续多次分段 (5分钟事件) ==========
分段文件 #1: /sdcard/SentryMode/.../APH_L3_..._BACK.mp4
分段文件 #2: /sdcard/SentryMode/.../APH_L3_..._BACK.mp4
分段文件 #3: /sdcard/SentryMode/.../APH_L3_..._BACK.mp4
✅ 测试通过: 连续分段成功,生成 3 个文件
```

---

### ✅ 集成测试 (VideoManagerIntegrationTest.java)

#### 测试1: 重复触发取消后向延迟
- **测试方法**: `testRepeatEventCancelsBackwardDelay()`
- **时间线**:
  ```
  0s:   事件1开始
  10s:  事件1结束 (启动15秒后向延迟)
  15s:  事件2触发 (取消延迟,继续录制)
  30s:  事件2结束 (启动新延迟)
  45s:  后向延迟完成,生成文件
  ```
- **验证点**: 只生成1个文件,包含事件1+事件2

---

#### 测试2: 正常后向延迟流程
- **测试方法**: `testNormalBackwardDelay()`
- **时间线**:
  ```
  0s:   事件开始
  20s:  事件结束 (启动15秒后向延迟)
  35s:  后向延迟完成,生成文件
  ```

---

#### 测试3: 多次重复触发
- **测试方法**: `testMultipleRepeatEvents()`
- **时间线**:
  ```
  0s:   事件1开始 → 5s:  结束
  10s:  事件2触发 → 15s: 结束
  20s:  事件3触发 → 30s: 结束
  45s:  最终后向延迟完成
  ```
- **验证点**: 生成1个连续录制文件

---

#### 测试4: isWriting 状态验证
- **测试方法**: `testIsWritingState()`
- **验证点**:
  - 初始: isWriting = false
  - 事件开始: isWriting = true
  - 事件结束: isWriting = false
  - 重复触发: isWriting = true

---

#### 测试5: 后向延迟最后1秒触发
- **测试方法**: `testLastSecondEventTrigger()`
- **时间线**:
  ```
  0s:   事件1开始
  10s:  事件1结束 (启动15秒后向延迟)
  24s:  距离结束还有1秒时,事件2触发
  ```
- **验证点**: 定时器成功取消,继续录制

---

## 手动测试场景 (设备测试)

### 场景1: 2分钟自动分段完整流程

**前置条件**:
1. 安装 Debug APK
2. 授予相机和存储权限
3. 确保有 200MB+ 可用空间

**操作步骤**:
1. 启动哨兵模式 (进入 ACTIVE 状态)
2. 触发告警事件 (APH)
3. 保持事件持续 **5 分钟**
4. 手动停止事件

**预期结果**:
- 生成 3 个视频文件 (2min + 2min + 1min)
- 文件命名: `APH_L2_YYYYMMDD_HHMMSS_BACK.mp4`
- 文件路径: `/sdcard/SentryMode/{timestamp}/`
- 日志输出:
  ```
  EventRecorder: Max duration reached: 120s, restart recording
  EventRecorder: Segment file generated: ...
  EventRecorder: Segment recording started: ...
  ```

**验证命令**:
```bash
# 查看生成的文件
adb shell ls -lh /sdcard/SentryMode/*/

# 验证文件大小 (约50MB/2分钟)
adb shell du -h /sdcard/SentryMode/

# 拉取文件到本地验证
adb pull /sdcard/SentryMode/ ./test_output/
```

---

### 场景2: 重复触发事件

**操作步骤**:
1. 启动哨兵模式
2. 触发事件1 (APL)
3. 等待 10 秒
4. 结束事件1
5. **等待 5 秒** (后向延迟进行中)
6. **触发事件2** (APL)
7. 等待 20 秒
8. 结束事件2
9. 等待 15 秒 (后向延迟)

**预期结果**:
- 只生成 **1 个文件**
- 文件包含: 事件1(10s) + 间隔(5s) + 事件2(20s) + 后向(15s) = 约 50s
- 日志输出:
  ```
  VideoManager: Already writing, cancel backward delay and continue
  EventRecorder: Backward delay canceled due to new event
  ```

---

### 场景3: 边界条件测试 - 后向延迟即将完成

**操作步骤**:
1. 启动哨兵模式
2. 触发事件1
3. 等待 10 秒
4. 结束事件1
5. **等待 14 秒** (距离延迟结束还有1秒)
6. **触发事件2**
7. 验证录制继续

**预期结果**:
- 后向延迟被成功取消
- 生成 1 个文件,包含事件1+事件2
- 日志无报错

---

## 性能测试

### 测试1: CPU/内存占用

**测试方法**:
```bash
# 监控 CPU 占用
adb shell top -p $(adb shell pidof com.autoai.sentrymode) -n 1

# 监控内存占用
adb shell dumpsys meminfo com.autoai.sentrymode
```

**验收标准**:
- CPU 占用 < 15% (录制时)
- 内存占用 < 200MB
- 无内存泄漏 (LeakCanary 验证)

---

### 测试2: 存储空间管理

**测试方法**:
```bash
# 模拟存储空间不足
adb shell df /sdcard

# 触发多次事件,生成大量文件
# 验证 LRU 回收机制
```

**验收标准**:
- 存储空间不足时正确拒绝录制
- LRU 回收旧文件释放空间
- 日志输出: "Insufficient storage space"

---

## 测试报告模板

### 测试执行记录

| 测试用例 | 预期结果 | 实际结果 | 状态 | 备注 |
|---------|---------|---------|------|------|
| EventRecorderTest.testMaxDurationAutoSegment | 生成2个分段文件 | ✅ 通过 | PASS | - |
| EventRecorderTest.testCancelBackwardDelay | 定时器成功取消 | ✅ 通过 | PASS | - |
| VideoManagerIntegrationTest.testRepeatEventCancelsBackwardDelay | 生成1个连续文件 | ✅ 通过 | PASS | - |
| 手动测试场景1: 5分钟事件 | 生成3个分段文件 | ⏳ 待测试 | - | - |
| 手动测试场景2: 重复触发 | 生成1个文件 | ⏳ 待测试 | - | - |
| 手动测试场景3: 边界条件 | 定时器取消成功 | ⏳ 待测试 | - | - |

### 缺陷记录

| 缺陷ID | 描述 | 严重级别 | 状态 | 修复版本 |
|-------|-----|---------|------|---------|
| BUG-001 | 缺少2分钟最大时长限制 | P0 | ✅ 已修复 | v1.1 |
| BUG-002 | 重复触发未取消后向延迟 | P1 | ✅ 已修复 | v1.1 |

---

## 常见问题排查

### Q1: 单元测试运行失败
**错误**: `MediaFormat not mocked`
**解决**: 在 `app/build.gradle` 中添加:
```gradle
testOptions {
    unitTests {
        includeAndroidResources = true
    }
}
```

---

### Q2: 真机测试无法录制
**可能原因**:
1. 权限未授予: `adb shell pm grant com.autoai.sentrymode android.permission.CAMERA`
2. 存储路径不存在: `adb shell mkdir -p /sdcard/SentryMode`
3. HAL 接口未实现: 检查 vendor HAL jar 是否加载

**调试方法**:
```bash
adb logcat -s EventRecorder:V VideoManager:V RecordController:V
```

---

### Q3: 文件未生成
**检查项**:
1. 存储空间是否充足: `adb shell df /sdcard`
2. MediaMuxer 是否报错: 查看日志 "Failed to release MediaMuxer"
3. 录制是否启动: 检查 isRecording() 状态

---

## 持续集成配置 (CI/CD)

### GitHub Actions 示例
```yaml
name: Unit Tests

on: [push, pull_request]

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v2
      - name: Set up JDK 11
        uses: actions/setup-java@v2
        with:
          java-version: '11'
      - name: Run Unit Tests
        run: ./gradlew test
      - name: Upload Test Report
        uses: actions/upload-artifact@v2
        with:
          name: test-report
          path: app/build/reports/tests/
```

---

## 下一步测试计划

- [ ] 补充 CircularBuffer 单元测试
- [ ] 补充 RecordController 单元测试
- [ ] 创建性能基准测试 (Benchmark)
- [ ] 创建端到端测试 (E2E)
- [ ] 集成到 CI/CD 流水线

---

**测试指南版本**: 1.0
**最后更新**: 2025-12-31
**维护者**: ICC Team