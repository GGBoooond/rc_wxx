# API 通知系统

内部 HTTP 通知服务：业务系统提交「调哪个供应商、用什么 Header/Body、打哪个地址」，服务先落盘并快速返回，后台异步投递、失败重试、可查状态。

## 问题理解

企业多个业务系统在注册、付款、下单等事件后，需通知外部供应商 HTTP(S) API。各供应商地址、Header、Body 不同，且可用性不可控。

业务系统的诉求：**不等供应商响应、不自己维护重试**，只把通知交给内部服务，并能在失败时查到原因。

## 系统边界

| 本系统解决 | 本系统不做 |
|-----------|-----------|
| 接收、校验、去重、持久化通知 | 多节点部署（JSONL 仅适合单实例） |
| 后台异步投递与失败重试 | 完整鉴权（默认可信内网） |
| 状态查询与失败原因展示 | 解析供应商响应体（HTTP 2xx = 成功） |
| 最终失败后负责人人工补救 | 无限重试（默认 24h 内最多 10 次） |

技术选型：**JDK 自带 HttpServer + 本地 JSONL**，不引入 Spring Boot、数据库、消息队列、第三方 JSON 库。

## 架构

```text
业务系统 --POST /notifications--> NotificationHttpServer
                                        |
                    NotificationService --> FileNotificationStore (JSONL)
                                        |
                                   DeliveryWorker --> HttpNotificationClient --> 外部供应商
```

持久化文件：

- `data/notifications/notifications.jsonl` — 通知状态
- `data/notifications/attempts.jsonl` — 投递尝试
- `data/notifications/manual-resolutions.jsonl` — 人工处理记录

## 核心设计

### 快速接收

`POST /notifications` 只做校验、去重、保存：新通知 `202`，重复提交 `409`（带已有 `id` 和 `duplicate=true`）。

### 投递语义：至少一次

尽量不漏发；网络超时、重启、重试时，供应商**可能收到重复请求**。用 `supplierId + businessReferenceId` 防重复提交，业务引用用于对账和供应商侧幂等。

### 失败处理

失败类型：连接失败、超时、非 2xx。

| 条件 | 结果 |
|------|------|
| 未达 10 次且未超 `retryDeadlineAt` | 回到 `PENDING` 重试 |
| 24h 内失败 10 次，或超过截止时间 | `FINAL_FAILED` |
| 负责人人工重试 | 回到 `PENDING` |
| 负责人标记已处理 | `MANUALLY_HANDLED`，不再自动投递 |

默认：`maxAttempts=10`，`retryDeadlineAt = createdAt + 24h`。

### 状态流转

```text
PENDING -> DELIVERING -> DELIVERED
PENDING -> DELIVERING -> PENDING（可重试失败）
PENDING -> DELIVERING -> FINAL_FAILED
FINAL_FAILED -> PENDING | MANUALLY_HANDLED
```

## API 速查

```bash
# 提交（maxAttempts 默认 10）
curl -X POST http://localhost:8080/notifications -H 'Content-Type: application/json' \
  -d '{"supplierId":"crm","businessReferenceId":"evt-001","targetUrl":"http://host/api","method":"POST","headers":{},"body":"{}"}'

# 查询
curl http://localhost:8080/notifications/{id}
curl 'http://localhost:8080/notifications?status=FINAL_FAILED&supplierId=crm'

# 负责人人工补救（需 X-Operator-Role: operator|developer）
curl -X POST http://localhost:8080/notifications/{id}/manual-retry \
  -H 'X-Operator-Role: operator' -H 'X-Operator-Id: ops-001' \
  -d '{"reason":"供应商已恢复"}'

curl -X POST http://localhost:8080/notifications/{id}/mark-handled \
  -H 'X-Operator-Role: developer' -H 'X-Operator-Id: dev-001' \
  -d '{"reason":"已线下补单"}'
```

## 运行

```bash
scripts/compile.sh
scripts/test.sh
java -cp out com.rcwxx.notification.App --port 8080 --data-dir data/notifications
```

要求 JDK 8+。`scripts/test.sh` 覆盖存储恢复、重试边界、重复提交、人工补救权限等核心场景。

## 工程取舍

| 方案 | 为什么不用 | 替代方案 | 何时升级 |
|------|-----------|---------|---------|
| 数据库 | 单实例 MVP，JSONL 已满足「不丢、可恢复、可追踪」 | 本地 JSONL 追加写 | 多实例、大量查询/审计 |
| 消息队列 | 增加部署和运维成本 | `DeliveryWorker` 轮询本地存储 | 流量暴涨、多 worker、削峰 |
| Spring Boot | 作业重点是投递逻辑，不是框架 | JDK `HttpServer` | 接口变复杂时再引入 |

存储层通过 `NotificationStore` 接口隔离，后续换数据库/队列时业务层改动最小。

## 演进方向

1. JSONL → 数据库（查询、事务、多实例）
2. 本地轮询 → 消息队列（削峰、多 worker）
3. 供应商级配置（重试、限流、Header 模板）
4. 监控告警、鉴权审计、多实例部署

## AI 使用说明

见 [`docs/AI_USAGE.md`](docs/AI_USAGE.md)。
