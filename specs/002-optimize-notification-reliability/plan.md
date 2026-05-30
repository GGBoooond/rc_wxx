# 实施计划：通知可靠性优化

**分支**: `002-optimize-notification-reliability` | **日期**: 2026-05-30 | **规格**: [spec.md](./spec.md)
**输入**: 功能规格来自 `/specs/002-optimize-notification-reliability/spec.md`

**Note**: This template is filled in by the `/speckit-plan` command. See `.specify/templates/plan-template.md` for the execution workflow.

**Language Rule**: Generated plans and related design artifacts MUST be written in Simplified Chinese unless the user explicitly requests another language.

## 摘要

在已有 Java 通知投递服务上做小步增强：把默认失败边界统一为“24 小时内最多
重试 10 次”，补上负责人才能执行的人工补救动作，增强状态查询和失败信息展示，
并把作业要求的系统边界、过度设计取舍、后续演进写进可验证的文档和接口契约。

本阶段继续沿用现有单体 Java 服务、本地追加文件和 JDK 自带 HTTP 能力，不引入
数据库、消息队列或新框架。这样可以把重点放在可靠性规则和可见性上，而不是把
第一版变成运维成本更高的平台。

## 技术上下文

**语言/版本**: Java 17 LTS  
**主要依赖**: 继续只使用 JDK；不新增框架、数据库、消息队列或第三方库  
**存储**: 继续使用 `data/notifications/notifications.jsonl` 和
`data/notifications/attempts.jsonl`，通过追加记录保存状态变化和投递尝试  
**测试**: 继续使用 `scripts/compile.sh` 和 `scripts/test.sh`，测试代码位于
`src/test/java/com/rcwxx/notification/`  
**目标平台**: 安装 JDK 17+ 的本地开发机或内部服务器  
**项目类型**: 单体 Java HTTP 服务  
**性能目标**: 95% 合法通知提交在 1 秒内返回；短时失败的供应商恢复后，99% 通知
在 5 分钟内完成投递；负责人 2 分钟内定位失败原因和下一步动作  
**约束**: 不让业务系统等待供应商响应；同一供应商和业务引用不能产生冲突任务；
失败通知在 24 小时内最多重试 10 次；只有运维或开发负责人能人工补救  
**规模/范围**: 继续面向单实例、小规模内部服务；多节点协同、跨机房容灾和集中式
消息平台只作为后续演进说明

## 章程检查

*门禁：必须在第 0 阶段调研前通过，并在第 1 阶段设计后再次检查。*

- **用户价值优先**: 通过。P1 是先把可靠性优化边界说清楚；P2、P3、P4 分别覆盖
  失败恢复、重复控制和人工处理，每个故事都有独立验证路径。
- **需求和决策说人话**: 通过。规格中没有未解决的 `NEEDS CLARIFICATION`；本计划
  明确了文件、接口、命令和行为。
- **完成前必须验证**: 通过。每个变更点都会在 `quickstart.md` 和测试计划中给出
  自动化或手动验证命令。
- **小步、可回退**: 通过。方案只改现有服务的规则、接口和文档，不重构成新平台。
- **Java 和干净代码**: 通过。继续使用 Java 和 JDK 自带能力，不新增中间件或框架。
- **项目知识可追踪**: 通过。决策记录在 `research.md`，数据变化在 `data-model.md`，
  接口变化在 `contracts/openapi.yaml`，验证路径在 `quickstart.md`。

## 项目结构

### 文档（本功能）

```text
specs/002-optimize-notification-reliability/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── openapi.yaml
└── tasks.md
```

### 源码（仓库根目录）

```text
src/main/java/com/rcwxx/notification/
├── App.java
├── api/
│   ├── JsonCodec.java
│   └── NotificationHttpServer.java
├── delivery/
│   └── HttpNotificationClient.java
├── domain/
│   ├── DeliveryAttempt.java
│   ├── DeliveryStatus.java
│   ├── ManualResolution.java
│   ├── NotificationRequest.java
│   └── SupplierTarget.java
├── service/
│   ├── DeliveryWorker.java
│   ├── DuplicateGuard.java
│   ├── NotificationService.java
│   └── RetryPolicy.java
└── storage/
    ├── FileNotificationStore.java
    └── NotificationStore.java

src/test/java/com/rcwxx/notification/
├── ManualResolutionTest.java
├── NotificationQueryTest.java
├── RestartRecoveryTest.java
├── RetryPolicyTest.java
├── DeliveryWorkerTest.java
├── ContractSmokeTest.java
├── NotificationValidationTest.java
├── NotificationServiceTest.java
├── JsonCodecTest.java
├── FileNotificationStoreTest.java
└── TestSupport.java

scripts/
├── compile.sh
└── test.sh
```

**结构决策**: 继续使用现有单体 Java 服务和 domain、service、storage、delivery、
api 分包。新增 `ManualResolution` 只表达人工补救记录，不引入新服务或新存储。

## 数据库和消息队列决策

### 数据库

【一句话大白话】：数据库能让查询、筛选和多实例共享数据更稳，但第一版会多出安装、
迁移、备份和连接管理成本。

【具体怎么做 (Actionable Steps)】：

- 当前阶段不引入数据库，继续使用 `FileNotificationStore` 写入
  `data/notifications/*.jsonl`。
- 在 `research.md` 记录数据库的优点、成本和暂不引入原因。
- 在 `data-model.md` 保持模型清楚，让以后迁移到数据库时能直接映射为表：
  `NotificationRequest`、`DeliveryAttempt`、`ManualResolution`。
- 当通知量达到“单机文件查询明显变慢、需要多实例共享状态、需要复杂报表或审计”时，
  再把存储从 `FileNotificationStore` 替换为数据库实现。

【潜在的大坑 (Gotchas)】：

- 不能因为“数据库更专业”就提前引入；作业第一版更看重边界和取舍。
- 本地文件不适合多实例同时写，如果以后要多节点部署，必须先换共享存储。
- 如果把查询和审计需求越做越重，继续硬撑 JSONL 会让代码变复杂。

**本阶段决策**: 不引入数据库。理由是当前目标是单实例、小规模内部服务，现有
JSONL 已能满足“已接收不丢、失败可追踪、重启后继续处理”。数据库放入后续演进。

### 消息队列

【一句话大白话】：消息队列能把“接收通知”和“慢慢投递”拆开，流量大时更抗压，但第一版
会多出队列服务、消费确认、重复消息和运维成本。

【具体怎么做 (Actionable Steps)】：

- 当前阶段不引入消息队列，继续使用 `DeliveryWorker` 从本地存储扫描待投递通知。
- 在 `RetryPolicy` 和 `DeliveryWorker` 中落实 24 小时 / 10 次边界，而不是把重试逻辑
  交给外部队列。
- 在 `research.md` 写明消息队列适合的后续触发条件：通知量暴涨、需要多投递 worker、
  需要削峰填谷、需要按供应商隔离消费。
- 后续真要引入时，应先定义清楚消息确认规则和去重键，仍然沿用
  `supplierId + businessReferenceId` 防重复。

【潜在的大坑 (Gotchas)】：

- 队列不会自动解决重复投递，反而会让“至少一次”带来的重复更常见。
- 如果没有持久化状态，只靠队列消息，查失败原因和人工补救会很难。
- 队列一旦引入，测试和本地运行会更重，不利于当前作业快速说明工程判断。

**本阶段决策**: 不引入消息队列。理由是现有后台 worker 已满足第一版异步投递；队列作为
后续高吞吐、多 worker、供应商隔离时的升级方向。

## 复杂度跟踪

> **仅当章程检查存在必须解释的违规项时填写**

| 违规项 | 为什么需要 | 为什么不采用更简单方案 |
|--------|------------|--------------------------|
| 无 | 不适用 | 不适用 |

## 设计后章程复查

- **用户价值优先**: 通过。四个用户故事都能独立验收。
- **需求和决策说人话**: 通过。调研、数据模型、契约和 quickstart 都使用简体中文。
- **完成前必须验证**: 通过。计划要求新增或更新自动化测试，并用 `scripts/test.sh` 验证。
- **小步、可回退**: 通过。不新增中间件，不改部署形态。
- **Java 和干净代码**: 通过。继续使用 Java 17 和现有源码结构。
- **项目知识可追踪**: 通过。所有关键决策都写入本功能目录。
