# 任务清单：HTTP 通知可靠投递服务

**输入**: `/specs/001-http-notification-delivery/` 下的设计文档  
**前置文档**: `plan.md`、`spec.md`、`research.md`、`data-model.md`、`contracts/openapi.yaml`、`quickstart.md`

**测试要求**: 本功能涉及可执行代码，必须包含自动化测试。第一版只使用 JDK，不引入新框架、数据库、消息队列或第三方库。

**组织方式**: 任务按用户故事分组，每个用户故事都能独立实现、独立测试。

## 格式：`[ID] [P?] [Story] 描述`

- **[P]**: 可并行执行，前提是修改不同文件且不依赖未完成任务
- **[Story]**: 仅用户故事阶段使用，例如 `[US1]`、`[US2]`、`[US3]`
- 每个任务都包含明确文件路径

## 阶段 1：项目初始化（共享基础）

**目的**: 建立 JDK-only Java 项目骨架和可重复执行的编译/测试入口。

- [X] T001 创建源码和测试目录结构 `src/main/java/com/rcwxx/notification/` 与 `src/test/java/com/rcwxx/notification/`
- [X] T002 [P] 创建构建脚本 `scripts/compile.sh`，使用 `javac` 编译 `src/main/java`
- [X] T003 [P] 创建测试脚本 `scripts/test.sh`，使用 `javac` 和 `java -ea` 运行 `src/test/java` 测试
- [X] T004 [P] 创建 `.gitignore`，忽略 `out/`、`out-test/`、`data/notifications/` 和系统临时文件

---

## 阶段 2：基础能力（阻塞所有用户故事）

**目的**: 完成所有用户故事都会依赖的领域模型、持久化接口、JSON 编解码和启动入口。

**关键点**: 本阶段完成前，不开始任何用户故事实现。

- [X] T005 [P] 创建投递状态枚举 `src/main/java/com/rcwxx/notification/domain/DeliveryStatus.java`
- [X] T006 [P] 创建通知请求模型 `src/main/java/com/rcwxx/notification/domain/NotificationRequest.java`
- [X] T007 [P] 创建投递尝试模型 `src/main/java/com/rcwxx/notification/domain/DeliveryAttempt.java`
- [X] T008 [P] 创建供应商目标模型 `src/main/java/com/rcwxx/notification/domain/SupplierTarget.java`
- [X] T009 创建重试策略 `src/main/java/com/rcwxx/notification/service/RetryPolicy.java`
- [X] T010 创建防重复键工具 `src/main/java/com/rcwxx/notification/service/DuplicateGuard.java`
- [X] T011 创建通知存储接口 `src/main/java/com/rcwxx/notification/storage/NotificationStore.java`
- [X] T012 创建本地文件存储实现 `src/main/java/com/rcwxx/notification/storage/FileNotificationStore.java`
- [X] T013 创建 JSON 编解码工具 `src/main/java/com/rcwxx/notification/api/JsonCodec.java`
- [X] T014 创建服务启动入口 `src/main/java/com/rcwxx/notification/App.java`
- [X] T015 [P] 为本地文件存储追加写入和重启加载创建测试 `src/test/java/com/rcwxx/notification/FileNotificationStoreTest.java`
- [X] T016 [P] 为 JSON 编解码创建测试 `src/test/java/com/rcwxx/notification/JsonCodecTest.java`

**检查点**: 领域模型、基础存储、JSON 编解码和启动入口可编译，基础测试可运行。

---

## 阶段 3：用户故事 1 - 提交外部通知（优先级：P1）

**目标**: 业务系统可以提交通知，服务快速返回“已接收”，并把通知保存为待投递。

**独立测试**: 提交一条合法广告注册通知，确认服务返回已接收结果，通知进入待投递状态；提交缺少目标地址或请求体的通知，确认服务拒绝并说明原因。

### 用户故事 1 测试

- [X] T017 [P] [US1] 为合法通知提交创建服务层测试 `src/test/java/com/rcwxx/notification/NotificationServiceTest.java`
- [X] T018 [P] [US1] 为缺少必填字段的通知提交创建校验测试 `src/test/java/com/rcwxx/notification/NotificationValidationTest.java`
- [X] T019 [P] [US1] 为 `POST /notifications` 契约创建冒烟测试 `src/test/java/com/rcwxx/notification/ContractSmokeTest.java`

### 用户故事 1 实现

- [X] T020 [US1] 创建通知服务 `src/main/java/com/rcwxx/notification/service/NotificationService.java`
- [X] T021 [US1] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 实现通知必填字段校验
- [X] T022 [US1] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 实现接收通知并保存为 `PENDING`
- [X] T023 [US1] 在 `src/main/java/com/rcwxx/notification/service/DuplicateGuard.java` 实现 `supplierId + businessReferenceId` 防重复判断
- [X] T024 [US1] 创建 HTTP 服务入口 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java`
- [X] T025 [US1] 在 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java` 实现 `POST /notifications`
- [X] T026 [US1] 在 `src/main/java/com/rcwxx/notification/App.java` 接入 `NotificationHttpServer` 和 `NotificationService`

**检查点**: 用户故事 1 可以独立演示：业务系统提交合法通知后得到已接收响应，非法通知被拒绝。

---

## 阶段 4：用户故事 2 - 可靠投递通知（优先级：P2）

**目标**: 服务在后台投递已接收通知，失败后自动重试，成功后停止重试，达到上限后标记最终失败。

**独立测试**: 使用一个先失败后成功的本地供应商桩服务，确认通知会重试并最终进入已送达；使用总是失败的目标，确认通知最终失败并保留失败原因。

### 用户故事 2 测试

- [X] T027 [P] [US2] 为先失败后成功的投递流程创建测试 `src/test/java/com/rcwxx/notification/DeliveryWorkerTest.java`
- [X] T028 [P] [US2] 为达到重试上限后的最终失败创建测试 `src/test/java/com/rcwxx/notification/RetryPolicyTest.java`
- [X] T029 [P] [US2] 为服务重启后继续处理待投递通知创建测试 `src/test/java/com/rcwxx/notification/RestartRecoveryTest.java`

### 用户故事 2 实现

- [X] T030 [US2] 创建 HTTP 投递客户端 `src/main/java/com/rcwxx/notification/delivery/HttpNotificationClient.java`
- [X] T031 [US2] 在 `src/main/java/com/rcwxx/notification/delivery/HttpNotificationClient.java` 实现按目标 URL、方法、Header、Body 发起 HTTP(S) 请求
- [X] T032 [US2] 创建后台投递任务 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java`
- [X] T033 [US2] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 实现读取 `PENDING` 通知并执行投递
- [X] T034 [US2] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 实现成功后标记 `DELIVERED`
- [X] T035 [US2] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 实现失败后记录 `DeliveryAttempt` 和 `latestFailureReason`
- [X] T036 [US2] 在 `src/main/java/com/rcwxx/notification/service/RetryPolicy.java` 实现重试间隔和最大重试次数判断
- [X] T037 [US2] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 实现达到重试上限后标记 `FINAL_FAILED`
- [X] T038 [US2] 在 `src/main/java/com/rcwxx/notification/App.java` 启动后台投递任务

**检查点**: 用户故事 2 可以独立演示：通知会自动投递、失败重试、成功停止、超过上限后最终失败。

---

## 阶段 5：用户故事 3 - 跟踪投递结果（优先级：P3）

**目标**: 运维人员或业务负责人可以查询通知状态、尝试次数、最后尝试时间和最近失败原因。

**独立测试**: 提交一条会失败的通知，等待重试完成后查询该通知，确认能看到最终失败状态、尝试次数和最近失败原因。

### 用户故事 3 测试

- [X] T039 [P] [US3] 为 `GET /notifications/{id}` 创建契约冒烟测试 `src/test/java/com/rcwxx/notification/ContractSmokeTest.java`
- [X] T040 [P] [US3] 为按状态和供应商查询通知列表创建测试 `src/test/java/com/rcwxx/notification/NotificationQueryTest.java`

### 用户故事 3 实现

- [X] T041 [US3] 在 `src/main/java/com/rcwxx/notification/storage/NotificationStore.java` 增加按 ID 查询和列表查询方法
- [X] T042 [US3] 在 `src/main/java/com/rcwxx/notification/storage/FileNotificationStore.java` 实现按 ID 查询和列表查询
- [X] T043 [US3] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 实现通知状态查询
- [X] T044 [US3] 在 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java` 实现 `GET /notifications/{id}`
- [X] T045 [US3] 在 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java` 实现 `GET /notifications?status=&supplierId=`
- [X] T046 [US3] 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 输出状态、尝试次数、最后尝试时间和最近失败原因

**检查点**: 用户故事 3 可以独立演示：可以查询单条通知和通知列表，并看到排查失败所需信息。

---

## 阶段 6：收尾与横切事项

**目的**: 清理代码、验证文档、确认没有引入未经确认的新技术。

- [X] T047 [P] 对照 `specs/001-http-notification-delivery/contracts/openapi.yaml` 检查接口实现一致性
- [X] T048 [P] 对照 `specs/001-http-notification-delivery/quickstart.md` 验证手动冒烟流程
- [X] T049 运行 `scripts/test.sh` 并修复发现的问题
- [X] T050 检查 `src/main/java/com/rcwxx/notification/`，删除不必要抽象和过度设计代码
- [X] T051 检查项目未新增未经确认的外部依赖，确认 `scripts/compile.sh` 仍只依赖 JDK
- [X] T052 更新 `specs/001-http-notification-delivery/quickstart.md` 中与最终命令不一致的内容

---

## 依赖与执行顺序

### 阶段依赖

- **阶段 1：项目初始化** 无依赖，可立即开始。
- **阶段 2：基础能力** 依赖阶段 1，完成前不能开始用户故事实现。
- **阶段 3：用户故事 1** 依赖阶段 2，是 MVP 范围。
- **阶段 4：用户故事 2** 依赖阶段 3 的通知接收和持久化能力。
- **阶段 5：用户故事 3** 依赖阶段 3 的通知数据，失败原因展示依赖阶段 4。
- **阶段 6：收尾** 依赖计划内目标用户故事完成。

### 用户故事依赖

- **US1 提交外部通知**: MVP，必须先完成。
- **US2 可靠投递通知**: 依赖 US1 已能保存待投递通知。
- **US3 跟踪投递结果**: 可在 US1 后开始基础查询；完整失败原因展示依赖 US2。

### 并行机会

- T002、T003、T004 可并行。
- T005、T006、T007、T008 可并行。
- T015、T016 可并行。
- 每个用户故事中的测试任务可先并行编写。
- US3 的查询接口可在 US2 投递细节完成前先实现基础状态查询。

---

## 并行执行示例

### 用户故事 1

```bash
Task: "T017 [US1] 创建 NotificationServiceTest"
Task: "T018 [US1] 创建 NotificationValidationTest"
Task: "T019 [US1] 创建 ContractSmokeTest 的 POST /notifications 场景"
```

### 用户故事 2

```bash
Task: "T027 [US2] 创建 DeliveryWorkerTest"
Task: "T028 [US2] 创建 RetryPolicyTest"
Task: "T029 [US2] 创建 RestartRecoveryTest"
```

### 用户故事 3

```bash
Task: "T039 [US3] 创建 GET /notifications/{id} 契约测试"
Task: "T040 [US3] 创建 NotificationQueryTest"
```

---

## 实施策略

### 先做 MVP（只做用户故事 1）

1. 完成阶段 1：项目初始化。
2. 完成阶段 2：基础能力。
3. 完成阶段 3：用户故事 1。
4. 停下来验证：业务系统能提交合法通知，非法通知会被拒绝。

### 增量交付

1. 交付 US1：内部系统可以把通知交给服务。
2. 交付 US2：通知可以后台投递、失败重试、最终失败。
3. 交付 US3：通知状态和失败原因可查询。

### 注意事项

- 不要引入 Spring、数据库、消息队列或第三方库，除非用户先确认。
- 每个任务完成后优先运行相关测试，再进入下一个任务。
- 任务描述中的路径是实施时应修改或创建的目标文件。
