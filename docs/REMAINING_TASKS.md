# 剩余开发任务清单

**更新日期**: 2026-01-03
**基于**: 功能补充需求分析报告 V1.0 + FEATURE_CHECKLIST.md

---

## 📊 完成进度概览

### 功能补充需求 (19项总计,已移除2项不需要的任务)

| 优先级 | 已完成 | 待开发 | 完成率 |
|-------|-------|-------|--------|
| **P0 核心** | 3/3 | 0 | ✅ 100% |
| **P1 高优先级** | 6/8 | 2 | ✅ 75% |
| **P2 中优先级** | 3/8 | 5 | ⚠️ 37.5% |
| **总计** | **12/19** | **7** | **63.2%** |

**已移除任务** (不适用于本项目):
- ❌ 后视镜展开控制 (MirrorController) - 非必需功能
- ❌ 脱敏质量检测 (DesensitizationReport) - 项目不关注

### 原计划任务

| 类型 | 工作量 | 说明 |
|------|-------|------|
| HAL集成 | 1.5天 | 高压接口 + 车身信号 |
| 算法SDK集成 | 4天 | 第三方算法SDK |
| 电源/车模式管理 | 2天 | 网络电源 + 车模式 |
| ODC条件检查 | 1天 | 多条件判断 |
| 主UI界面开发 | 2.5天 | 主控界面 |
| 性能优化/测试 | 7天 | GPU加速 + 集成测试 |

---

## ❌ 待开发任务详细清单

### P1 高优先级 (2项,剩余2天)

#### 1. CAN信号同步 (ScheduleCanSignalManager)

**工作量**: 1天
**依赖**: CAN协议文档
**功能描述**:
- 预约开启/结束时同步CAN信号 `SentryScheduleState`
- 通知MCU/仪表显示预约状态
- 信号值: 0=无预约, 1=已预约未开始, 2=预约进行中

**文件**:
```
core/schedule/ScheduleCanSignalManager.java
```

**集成点**:
- ScheduleManager.addSchedule() → 发送信号1
- ScheduleExecutor触发 → 发送信号2
- ScheduleManager.removeSchedule() → 发送信号0

---

#### 2. OTA互斥监控 (CarSignalManager增强)

**工作量**: 1天
**依赖**: HAL接口文档
**功能描述**:
- 监听OTA状态信号 `OtaUpdateState`
- OTA进行中 (state=2) → 触发 SystemFaultEvent
- ACTIVE状态下每5秒检查一次OTA状态

**文件**:
```
core/carsignal/CarSignalManager.java (增强)
core/statemachine/events/OtaConflictEvent.java
```

**集成点**:
- CarSignalManager.registerOtaListener()
- SentrySideEffectExecutor.handleEnterActive() → 启动OTA监控

---

### P2 中优先级 (5项,剩余7天)

#### 3. 敏感区域屏蔽 (SensitiveAreaChecker)

**工作量**: 2天
**依赖**: 敏感区域GPS坐标列表
**功能描述**:
- GPS定位获取车辆位置
- 与敏感区域坐标对比 (港口/工厂/军事区域)
- 区域内禁止录制,拒绝启动

**文件**:
```
core/location/SensitiveAreaChecker.java
core/location/GpsProvider.java
assets/sensitive_areas.json
```

**集成点**:
- SentrySideEffectExecutor.handleEnterActive() → 检查敏感区域
- 敏感区域内 → 触发 SystemFaultEvent("处于敏感区域")

---

#### 4. 远程视频查看 (视频列表同步 + 推流)

**工作量**: 3天
**依赖**: 云端API接口
**功能描述**:
- 视频列表同步到云端 (元数据: 文件名/时间戳/事件类型/缩略图)
- APP查询视频列表
- APP请求实时推流 (RTMP/HLS)
- 推流鉴权: Token验证

**文件**:
```
core/network/VideoListSyncManager.java
core/network/VideoStreamingServer.java
core/network/api/VideoListApi.java
```

**集成点**:
- EventRecorder.onRecordComplete() → 上传元数据到云端
- CloudAdapter新增接口: syncVideoList(), startStreaming()

---

#### 5. 互斥管理器 (MutexManager)

**工作量**: 1天
**依赖**: 无
**功能描述**:
- 管理哨兵模式与其他功能的互斥关系
- 互斥功能: OTA更新、行车记录仪、远程诊断
- 冲突检测 + 优先级仲裁 (哨兵模式优先级: P2)

**文件**:
```
core/mutex/MutexManager.java
core/mutex/MutexConfig.java
```

**集成点**:
- SentrySideEffectExecutor.handleEnterActive() → 检查互斥
- 检测到高优先级功能 → 触发 SystemFaultEvent

---

#### 6. 法律声明界面 (LegalDisclaimerActivity)

**工作量**: 1天
**依赖**: 无
**功能描述**:
- 首次启动时展示法律声明
- 用户必须同意后才能使用哨兵模式
- 同意状态持久化 (SharedPreferences)

**文件**:
```
ui/activity/LegalDisclaimerActivity.java
res/layout/activity_legal_disclaimer.xml
res/values/strings.xml (法律声明文本)
```

**集成点**:
- SentryService.onCreate() → 检查是否已同意
- 未同意 → 启动 LegalDisclaimerActivity

---

#### 7. 风险事件统计界面 (StatisticsSummary)

**工作量**: 1天
**依赖**: 无
**功能描述**:
- 展示统计数据: 总录制次数、高风险事件数、低风险事件数
- 按时间范围筛选 (本周/本月/全部)
- 统计图表展示 (柱状图/折线图)

**文件**:
```
ui/activity/StatisticsActivity.java
ui/model/StatisticsSummary.java
res/layout/activity_statistics.xml
```

**集成点**:
- MainActivity新增"统计"按钮
- 从AlarmCounterManager读取统计数据

---

#### 8. 话术提示规范化 (MessageProvider)

**工作量**: 0.5天
**依赖**: 无
**功能描述**:
- 统一管理所有用户提示话术
- 支持多语言 (中文/英文)
- Toast/Notification/Dialog消息统一接口

**文件**:
```
utils/MessageProvider.java
res/values/messages.xml
res/values-en/messages.xml
```

**集成点**:
- 全局替换所有硬编码字符串为 MessageProvider调用

---

#### 9. TBOX网络唤醒 (TboxWakeupReceiver)

**工作量**: 0.5天
**依赖**: TBOX协议文档
**功能描述**:
- 接收TBOX网络唤醒信号 (远程控制触发)
- 广播接收器监听 `com.tbox.WAKEUP_SENTRY`
- 解析Intent参数 (敏感度/时长)

**文件**:
```
core/network/TboxWakeupReceiver.java
```

**集成点**:
- AndroidManifest.xml注册广播接收器
- TboxWakeupReceiver.onReceive() → 发送 UserStartEvent

---

#### 10. UI状态优化

**工作量**: 1天
**依赖**: 主UI界面完成
**功能描述**:
- 实时状态监听优化 (降低刷新频率)
- 状态转换动画效果
- 错误提示优化 (更友好的错误信息)

**文件**:
- MainActivity.java (优化)
- SentryViewModel.java (优化)

---

### P0 原计划任务 (5.5天)

#### 11. 集成HAL高压接口

**工作量**: 0.5天
**依赖**: HAL接口文档
**功能描述**:
- 替换HvController中的Mock实现
- 集成真实HAL接口: `requestHighVoltage()`, `getHighVoltageStatus()`

**文件**:
- core/power/HvController.java

---

#### 12. 集成HAL车身信号

**工作量**: 1天
**依赖**: HAL接口文档
**功能描述**:
- 注册车身信号监听器
- 集成真实HAL接口: 设防/解防/点火/P档/SOC

**文件**:
- core/carsignal/CarSignalManager.java

---

#### 13. 算法SDK集成

**工作量**: 4天
**依赖**: 第三方算法SDK
**功能描述**:
- 集成第三方算法SDK
- 实现AlgorithmAdapter接口
- 风险事件回调处理

**文件**:
```
core/algorithm/AlgorithmController.java
core/algorithm/adapter/ThirdPartyAlgorithmAdapter.java
```

---

### P1 原计划任务 (5.5天)

#### 14. 网络电源管理

**工作量**: 1天
**依赖**: HAL接口文档
**功能描述**:
- 网络模块唤醒/休眠控制
- 超时监控 (30秒)

**文件**:
```
core/power/NetworkPowerController.java
```

---

#### 15. 车模式管理

**工作量**: 1天
**依赖**: HAL接口文档
**功能描述**:
- 进入/退出哨兵车模式
- 车模式状态监听

**文件**:
```
core/carsignal/CarModeController.java
```

---

#### 16. ODC条件检查

**工作量**: 1天
**依赖**: HAL接口文档
**功能描述**:
- 电源模式/里程/车模式/车速多条件检查
- 条件不满足时拒绝启动

**文件**:
```
core/carsignal/OdcConditionChecker.java
```

---

#### 17. 主UI界面开发

**工作量**: 2.5天
**依赖**: 无
**功能描述**:
- 生产级主控界面 (替换测试UI)
- 状态实时显示
- 完整功能入口

**文件**:
```
ui/activity/MainActivity.java (重构)
res/layout/activity_main.xml (重构)
```

---

### P3 低优先级 (7天)

#### 18. 性能优化 (GPU加速)

**工作量**: 3天
**功能描述**:
- 视频脱敏GPU加速
- 降低CPU占用

---

#### 19. 集成测试套件

**工作量**: 2天
**功能描述**:
- 端到端集成测试
- 自动化测试脚本

---

#### 20. UI自动化测试

**工作量**: 2天
**功能描述**:
- Espresso UI测试
- 回归测试套件

---

## 📈 时间规划建议

### 第一周 (P1高优先级,2天)

- CAN信号同步 (1天)
- OTA互斥监控 (1天)

### 第二周 (P2中优先级,5天)

- 敏感区域屏蔽 (2天)
- 远程视频查看 (3天)

### 第三周 (P2中优先级收尾,5天)

- 互斥管理器 (1天)
- 法律声明界面 (1天)
- 风险事件统计界面 (1天)
- 话术提示规范化 (0.5天)
- TBOX网络唤醒 (0.5天)
- UI状态优化 (1天)

### 第四周 (HAL集成,1.5天)

- 集成HAL高压接口 (0.5天)
- 集成HAL车身信号 (1天)

### 第五-六周 (算法集成,4天)

- 算法SDK集成 (4天)

### 第七周 (电源/车模式,3天)

- 网络电源管理 (1天)
- 车模式管理 (1天)
- ODC条件检查 (1天)

### 第八周 (主UI开发,2.5天)

- 主UI界面开发 (2.5天)

### 第九-十周 (性能优化/测试,7天)

- 性能优化 (GPU加速) (3天)
- 集成测试套件 (2天)
- UI自动化测试 (2天)

**总计**: 约8周 (1人全职,已移除2个不需要的任务,节省2天)

---

## 🎯 关键里程碑

| 里程碑 | 完成标准 | 预计时间 |
|-------|---------|---------|
| **M4: 功能补充需求收尾** | 完成7项功能缺口 (已移除2项不需要的任务) | 第1-3周 |
| **M5: HAL集成** | 高压/车身信号HAL集成完成 | 第4周 |
| **M6: 算法集成** | 第三方算法SDK集成完成 | 第5-6周 |
| **M7: 生产就绪** | 电源/车模式/主UI开发完成 | 第7-8周 |
| **M8: 交付上线** | 性能优化/测试完成 | 第9-10周 |

---

**文档维护**: 每周更新
**负责人**: ICC Team
**最后更新**: 2026-01-03
