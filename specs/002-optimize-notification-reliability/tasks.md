# Tasks: 通知可靠性优化

**Input**: Design documents from `/specs/002-optimize-notification-reliability/`
**Prerequisites**: `plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/openapi.yaml`, `quickstart.md`

**Tests**: 本功能涉及可执行代码变更，必须先补自动化测试，再实现代码。

**Organization**: 任务按用户故事拆分，保证每个故事都能独立实现和验证。

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 可并行执行，通常是不改同一个文件、且不依赖未完成任务。
- **[Story]**: 用户故事标签，例如 `[US1]`、`[US2]`。
- 每个任务都写明具体文件路径。

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: 确认当前项目基础可用，不引入数据库、消息队列或新框架。

- [X] T001 运行 `scripts/compile.sh` 确认当前 Java 源码可编译
- [X] T002 运行 `scripts/test.sh` 记录当前测试基线
- [X] T003 [P] 对照 `specs/002-optimize-notification-reliability/contracts/openapi.yaml` 检查现有接口缺口并记录到 `specs/002-optimize-notification-reliability/quickstart.md`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: 完成所有用户故事都会用到的状态、字段和存储基础。

**CRITICAL**: 本阶段完成前，不开始用户故事实现。

- [X] T004 [P] 在 `src/main/java/com/rcwxx/notification/domain/DeliveryStatus.java` 增加 `MANUALLY_HANDLED` 状态
- [X] T005 [P] 在 `src/main/java/com/rcwxx/notification/domain/ManualResolution.java` 新增人工处理记录模型
- [X] T006 在 `src/main/java/com/rcwxx/notification/domain/NotificationRequest.java` 增加 `retryDeadlineAt` 字段和读取方法
- [X] T007 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 序列化和反序列化 `retryDeadlineAt`、`maxAttempts`、`MANUALLY_HANDLED`
- [X] T008 在 `src/main/java/com/rcwxx/notification/storage/NotificationStore.java` 增加保存和查询人工处理记录的方法
- [X] T009 在 `src/main/java/com/rcwxx/notification/storage/FileNotificationStore.java` 增加 `manual-resolutions.jsonl` 的加载、追加和查询逻辑
- [X] T010 [P] 在 `src/test/java/com/rcwxx/notification/JsonCodecTest.java` 增加 `retryDeadlineAt` 和 `MANUALLY_HANDLED` 的编解码测试
- [X] T011 [P] 在 `src/test/java/com/rcwxx/notification/FileNotificationStoreTest.java` 增加人工处理记录持久化和重启加载测试

**Checkpoint**: 状态、字段和存储基础完成后，所有用户故事可以开始。

---

## Phase 3: User Story 1 - 明确可靠投递边界 (Priority: P1) MVP

**Goal**: 代码和文档都能清楚体现：当前不引入数据库、消息队列或新平台，重点是可靠性规则和可验证边界。

**Independent Test**: 运行文档检查和现有测试后，能确认计划、调研、quickstart 与代码默认值一致。

### Tests for User Story 1

- [X] T012 [P] [US1] 在 `src/test/java/com/rcwxx/notification/NotificationValidationTest.java` 增加默认 `maxAttempts` 为 10 的校验测试
- [X] T013 [P] [US1] 在 `src/test/java/com/rcwxx/notification/RetryPolicyTest.java` 增加 24 小时重试边界的测试

### Implementation for User Story 1

- [X] T014 [US1] 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 将默认 `maxAttempts` 从 3 调整为 10
- [X] T015 [US1] 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 为新通知默认设置 `retryDeadlineAt = createdAt + 24 小时`
- [X] T016 [US1] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 校验默认自动重试不得超过 24 小时
- [X] T017 [US1] 在 `src/main/java/com/rcwxx/notification/service/RetryPolicy.java` 增加“达到 10 次或超过 24 小时即最终失败”的判断
- [X] T018 [US1] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 使用新的 `RetryPolicy` 规则决定 `FINAL_FAILED`
- [X] T019 [US1] 更新 `README.md`，说明本阶段不引入数据库和消息队列的原因及后续触发条件

**Checkpoint**: 用户故事 1 完成后，默认可靠性边界和取舍说明可单独验收。

---

## Phase 4: User Story 2 - 提升失败后的可恢复能力 (Priority: P2)

**Goal**: 外部供应商失败、服务重启或长时间不可用时，通知不丢失，并能按 24 小时 / 10 次规则进入最终失败。

**Independent Test**: 模拟供应商持续失败和服务重启，通知最终进入 `FINAL_FAILED`，且失败原因、尝试次数、下一步状态可查询。

### Tests for User Story 2

- [X] T020 [P] [US2] 在 `src/test/java/com/rcwxx/notification/DeliveryWorkerTest.java` 增加第 10 次失败进入 `FINAL_FAILED` 的测试
- [X] T021 [P] [US2] 在 `src/test/java/com/rcwxx/notification/RestartRecoveryTest.java` 增加带 `retryDeadlineAt` 的重启恢复测试
- [X] T022 [P] [US2] 在 `src/test/java/com/rcwxx/notification/RetryPolicyTest.java` 增加超过 24 小时后不再继续自动重试的测试

### Implementation for User Story 2

- [X] T023 [US2] 在 `src/main/java/com/rcwxx/notification/domain/NotificationRequest.java` 增加最终失败边界相关状态更新逻辑
- [X] T024 [US2] 在 `src/main/java/com/rcwxx/notification/storage/FileNotificationStore.java` 确保 `retryDeadlineAt` 重启后能恢复
- [X] T025 [US2] 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 在状态响应里输出 `retryDeadlineAt`、`maxAttempts`、`latestFailureReason`
- [X] T026 [US2] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 确保最终失败时写入失败投递尝试记录
- [X] T027 [US2] 更新 `specs/002-optimize-notification-reliability/quickstart.md`，补充 10 次失败和重启恢复的验证命令

**Checkpoint**: 用户故事 2 完成后，失败恢复和最终失败规则可单独验收。

---

## Phase 5: User Story 3 - 防止重复通知造成业务副作用 (Priority: P3)

**Goal**: 同一供应商和业务引用重复提交时，不产生冲突任务；重试带来的重复风险在文档和响应中清楚可见。

**Independent Test**: 重复提交相同 `supplierId + businessReferenceId`，系统返回已有通知，不创建第二条冲突任务。

### Tests for User Story 3

- [X] T028 [P] [US3] 在 `src/test/java/com/rcwxx/notification/NotificationServiceTest.java` 增加已最终失败通知再次提交仍返回已有记录的测试
- [X] T029 [P] [US3] 在 `src/test/java/com/rcwxx/notification/ContractSmokeTest.java` 增加重复提交响应包含 `duplicate=true` 的契约测试

### Implementation for User Story 3

- [X] T030 [US3] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 确认重复判断覆盖 `PENDING`、`DELIVERING`、`DELIVERED`、`FINAL_FAILED`、`MANUALLY_HANDLED`
- [X] T031 [US3] 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 确保重复提交响应包含原通知 `id`、`status` 和 `duplicate=true`
- [X] T032 [US3] 在 `src/main/java/com/rcwxx/notification/storage/FileNotificationStore.java` 保持 `supplierId + businessReferenceId` 查重结果稳定
- [X] T033 [US3] 更新 `README.md`，说明“至少一次投递”下供应商可能收到重复请求，以及业务引用如何用于对账

**Checkpoint**: 用户故事 3 完成后，重复提交和重复投递风险可单独验收。

---

## Phase 6: User Story 4 - 让问题可看见、可处理 (Priority: P4)

**Goal**: 负责人能查询失败通知、看见失败原因，并对最终失败通知执行人工重试或标记已处理；普通业务使用方不能执行补救。

**Independent Test**: 制造最终失败通知后，普通业务身份补救返回 `403`，负责人身份补救返回 `200`，状态和人工处理记录正确保存。

### Tests for User Story 4

- [X] T034 [P] [US4] 在 `src/test/java/com/rcwxx/notification/ManualResolutionTest.java` 增加普通业务身份人工重试返回 `403` 的测试
- [X] T035 [P] [US4] 在 `src/test/java/com/rcwxx/notification/ManualResolutionTest.java` 增加负责人手动重试后状态回到 `PENDING` 的测试
- [X] T036 [P] [US4] 在 `src/test/java/com/rcwxx/notification/ManualResolutionTest.java` 增加负责人标记已处理后状态变为 `MANUALLY_HANDLED` 的测试
- [X] T037 [P] [US4] 在 `src/test/java/com/rcwxx/notification/NotificationQueryTest.java` 增加按 `businessReferenceId`、`createdFrom`、`createdTo` 查询的测试
- [X] T038 [P] [US4] 在 `src/test/java/com/rcwxx/notification/ContractSmokeTest.java` 增加 `/manual-retry` 和 `/mark-handled` 的契约测试

### Implementation for User Story 4

- [X] T039 [US4] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 增加 `manualRetry` 和 `markHandled` 服务方法
- [X] T040 [US4] 在 `src/main/java/com/rcwxx/notification/service/NotificationService.java` 校验 `X-Operator-Role` 只允许 `operator` 或 `developer`
- [X] T041 [US4] 在 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java` 增加 `POST /notifications/{id}/manual-retry` 路由
- [X] T042 [US4] 在 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java` 增加 `POST /notifications/{id}/mark-handled` 路由
- [X] T043 [US4] 在 `src/main/java/com/rcwxx/notification/api/NotificationHttpServer.java` 支持 `businessReferenceId`、`createdFrom`、`createdTo` 查询参数
- [X] T044 [US4] 在 `src/main/java/com/rcwxx/notification/storage/NotificationStore.java` 扩展列表查询参数以支持业务引用和创建时间范围
- [X] T045 [US4] 在 `src/main/java/com/rcwxx/notification/storage/FileNotificationStore.java` 实现业务引用和创建时间范围筛选
- [X] T046 [US4] 在 `src/main/java/com/rcwxx/notification/api/JsonCodec.java` 增加人工处理请求体解析和错误响应输出
- [X] T047 [US4] 在 `src/main/java/com/rcwxx/notification/service/DeliveryWorker.java` 确保 `MANUALLY_HANDLED` 不会被后台任务再次投递

**Checkpoint**: 用户故事 4 完成后，失败查询和人工补救可单独验收。

---

## Phase 7: Polish & Cross-Cutting Concerns

**Purpose**: 收尾验证、文档同步和作业说明完善。

- [X] T048 [P] 更新 `specs/002-optimize-notification-reliability/contracts/openapi.yaml`，确保字段和最终接口实现一致
- [X] T049 [P] 更新 `specs/002-optimize-notification-reliability/data-model.md`，确保字段和最终代码一致
- [X] T050 [P] 更新 `specs/002-optimize-notification-reliability/quickstart.md`，确保命令可以按最终接口执行
- [X] T051 更新 `README.md`，补充系统边界、可靠性语义、失败处理、数据库和消息队列取舍、后续演进
- [X] T052 更新 `docs/` 下 AI 使用说明文档，说明 AI 帮助点、未采纳建议和人工决策原因
- [X] T053 运行 `scripts/compile.sh` 验证最终编译结果
- [X] T054 运行 `scripts/test.sh` 验证完整自动化测试
- [X] T055 按 `specs/002-optimize-notification-reliability/quickstart.md` 执行手动冒烟检查并记录结果到 `README.md`

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: 无依赖，可以立即开始。
- **Foundational (Phase 2)**: 依赖 Setup，完成前不开始用户故事。
- **US1 (Phase 3)**: 依赖 Foundational，是 MVP。
- **US2 (Phase 4)**: 依赖 Foundational，可在 US1 后顺序实现，也可与 US3 部分并行。
- **US3 (Phase 5)**: 依赖 Foundational，可在 US1 后顺序实现。
- **US4 (Phase 6)**: 依赖 Foundational，实际落地时建议在 US2 后实现，因为人工补救依赖最终失败状态。
- **Polish (Phase 7)**: 依赖已选择完成的用户故事。

### User Story Dependencies

- **User Story 1 (P1)**: MVP，完成后即可展示边界和取舍。
- **User Story 2 (P2)**: 依赖基础字段和重试规则。
- **User Story 3 (P3)**: 依赖基础查重逻辑，可独立验证。
- **User Story 4 (P4)**: 依赖 `FINAL_FAILED` 和 `MANUALLY_HANDLED` 状态，建议在 US2 后完成。

### Within Each User Story

- 先写测试，确认失败，再实现代码。
- 模型字段先于编解码。
- 服务层先于 HTTP 路由。
- 存储接口先于文件存储实现。
- 每个故事完成后运行对应测试，再进入下一故事。

### Parallel Opportunities

- T003、T010、T011 可与部分基础模型工作并行。
- US2 的 T020、T021、T022 可以并行编写。
- US4 的 T034、T035、T036、T037、T038 可以并行编写，但实现阶段会集中修改 `NotificationService.java` 和 `NotificationHttpServer.java`。
- Phase 7 中 T048、T049、T050 可以并行。

---

## Parallel Example: User Story 2

```bash
Task: "在 src/test/java/com/rcwxx/notification/DeliveryWorkerTest.java 增加第 10 次失败进入 FINAL_FAILED 的测试"
Task: "在 src/test/java/com/rcwxx/notification/RestartRecoveryTest.java 增加带 retryDeadlineAt 的重启恢复测试"
Task: "在 src/test/java/com/rcwxx/notification/RetryPolicyTest.java 增加超过 24 小时后不再继续自动重试的测试"
```

## Parallel Example: User Story 4

```bash
Task: "在 src/test/java/com/rcwxx/notification/ManualResolutionTest.java 增加普通业务身份人工重试返回 403 的测试"
Task: "在 src/test/java/com/rcwxx/notification/NotificationQueryTest.java 增加按 businessReferenceId、createdFrom、createdTo 查询的测试"
Task: "在 src/test/java/com/rcwxx/notification/ContractSmokeTest.java 增加 /manual-retry 和 /mark-handled 的契约测试"
```

---

## Implementation Strategy

### MVP First (User Story 1 Only)

1. 完成 Phase 1 和 Phase 2。
2. 完成 US1 的测试和实现。
3. 运行 `scripts/compile.sh` 和 `scripts/test.sh`。
4. 停下来验证：默认 10 次、24 小时边界、数据库/消息队列取舍说明都已体现。

### Incremental Delivery

1. US1：先明确可靠性边界和默认规则。
2. US2：补齐失败恢复和最终失败。
3. US3：巩固重复提交和重复投递风险说明。
4. US4：补齐负责人查询和人工补救。
5. Phase 7：同步文档、契约和最终验证。

### Notes

- 不新增数据库、消息队列、框架或第三方库。
- 每个故事完成后至少运行相关测试；最终必须运行 `scripts/test.sh`。
- 不把供应商内部业务成功当作本系统承诺，本系统只确认 HTTP 层面投递结果。
