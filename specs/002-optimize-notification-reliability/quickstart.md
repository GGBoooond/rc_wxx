# 快速开始：通知可靠性优化

## 目标

验证本次优化是否做到：失败通知按 24 小时 / 10 次边界进入最终失败，负责人可以人工补救，
普通业务使用方不能补救，失败状态可以快速查询。

## 前置条件

- JDK 17 或更高版本。
- 不需要数据库、队列、框架或外部依赖。
- 已在仓库根目录执行命令。

## 接口缺口对照（2026-05-30 实现前）

对照 `contracts/openapi.yaml`，实现前已有接口与目标差距如下：

| 能力 | 实现前 | 本次补齐 |
|------|--------|----------|
| 默认 `maxAttempts` | 3 | 10 |
| `retryDeadlineAt` 字段 | 无 | 默认 `createdAt + 24 小时` |
| `MANUALLY_HANDLED` 状态 | 无 | 已支持 |
| `POST /notifications/{id}/manual-retry` | 无 | 已支持 |
| `POST /notifications/{id}/mark-handled` | 无 | 已支持 |
| 列表查询 `businessReferenceId` | 无 | 已支持 |
| 列表查询 `createdFrom` / `createdTo` | 无 | 已支持 |
| 人工处理记录持久化 | 无 | `manual-resolutions.jsonl` |

## 构建

```bash
scripts/compile.sh
```

## 运行测试

```bash
scripts/test.sh
```

## 运行服务

```bash
java -cp out com.rcwxx.notification.App --port 8080 --data-dir data/notifications
```

## 手动冒烟检查

1. 启动一个总是返回失败的本地供应商桩服务。

2. 提交一条通知，不指定 `maxAttempts`。

```bash
curl -i -X POST http://localhost:8080/notifications \
  -H 'Content-Type: application/json' \
  -d '{
    "supplierId": "crm",
    "businessReferenceId": "subscription-20260530-0001",
    "targetUrl": "http://localhost:9090/contact-status",
    "method": "POST",
    "headers": {
      "Content-Type": "application/json"
    },
    "body": "{\"contactId\":\"c-1001\",\"status\":\"paid\"}"
  }'
```

预期结果：服务返回 `202 Accepted`，响应里包含通知 `id`，默认最大尝试次数为 10。

3. 等待或通过测试时钟模拟达到 10 次失败。

```bash
# 自动化验证：10 次失败后进入 FINAL_FAILED
scripts/test.sh
# 其中 DeliveryWorkerTest 会模拟连续 10 次失败
```

预期结果：通知状态变成 `FINAL_FAILED`，并能看到 `attemptCount = 10` 和
`latestFailureReason`。

3.1 验证重启后 `retryDeadlineAt` 仍可恢复：

```bash
# 自动化验证：RestartRecoveryTest
scripts/test.sh
```

预期结果：重启加载后 `retryDeadlineAt` 与提交时一致，未完成通知继续投递。

4. 查询失败通知列表。

```bash
curl -s 'http://localhost:8080/notifications?status=FINAL_FAILED&supplierId=crm'
```

预期结果：返回列表包含该通知，且包含最近失败原因、最近尝试时间和下一步状态。

5. 使用普通业务身份尝试人工重试。

```bash
curl -i -X POST http://localhost:8080/notifications/{id}/manual-retry \
  -H 'Content-Type: application/json' \
  -H 'X-Operator-Role: business' \
  -H 'X-Operator-Id: app-a' \
  -d '{"reason":"try again"}'
```

预期结果：服务返回 `403`，提示当前调用方不能执行人工补救。

6. 使用负责人身份人工重试。

```bash
curl -i -X POST http://localhost:8080/notifications/{id}/manual-retry \
  -H 'Content-Type: application/json' \
  -H 'X-Operator-Role: operator' \
  -H 'X-Operator-Id: ops-001' \
  -d '{"reason":"供应商配置已修复，重新投递"}'
```

预期结果：服务返回 `200`，通知重新进入 `PENDING`，并写入人工处理记录。

7. 对最终失败通知标记已人工处理。

```bash
curl -i -X POST http://localhost:8080/notifications/{id}/mark-handled \
  -H 'Content-Type: application/json' \
  -H 'X-Operator-Role: developer' \
  -H 'X-Operator-Id: dev-001' \
  -d '{"reason":"已通过供应商后台手动补单"}'
```

预期结果：服务返回 `200`，通知状态变成 `MANUALLY_HANDLED`，不会再被自动重试。

## 验证重点

- `scripts/test.sh` 必须通过。
- 重启服务后，未完成通知仍能继续处理。
- 已进入 `MANUALLY_HANDLED` 的通知不会被后台任务再次投递。
- 同一 `supplierId + businessReferenceId` 重复提交仍然不会产生冲突任务。
