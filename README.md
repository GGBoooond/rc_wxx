# rc_wxx - API 通知系统设计与实现

## 一句话说明

这是一个内部 HTTP 通知服务：业务系统把“要通知哪个供应商、用什么 Header 和 Body 调哪个地址”交给它，它先保存下来并快速返回，然后由后台任务慢慢投递、失败重试、最终记录结果。

## 我对问题的理解

企业内部有多个业务系统，它们在用户注册、付款成功、购买商品等关键事件发生后，需要通知外部供应商的 HTTP(S) API。

这些供应商的接口各不相同：

- 请求地址不同。
- Header 不同。
- Body 格式不同。
- 失败原因和恢复时间也不可控。

业务系统真正想要的是：不要自己维护一套重试逻辑，也不要因为外部供应商慢或挂了而拖慢主流程。所以这个服务的核心职责是：

- 接收通知请求。
- 持久化保存，避免服务重启后丢通知。
- 在后台投递到目标 HTTP(S) 地址。
- 失败后按上限重试。
- 成功或最终失败后可查询状态。

## 当前实现范围

已解决的问题：

- `POST /notifications`：接收业务系统提交的通知。
- 必填字段校验：`supplierId`、`businessReferenceId`、`targetUrl`、`method`、`body`。
- 允许的 HTTP 方法：`POST`、`PUT`、`PATCH`。
- 目标地址必须是 `http` 或 `https`。
- 同一个 `supplierId + businessReferenceId` 重复提交时，不创建第二条通知。
- 本地 JSONL 文件保存通知和投递尝试记录。
- 服务重启后重新加载未完成通知。
- 后台任务每秒扫描待投递通知。
- 投递成功后标记为 `DELIVERED`。
- 投递失败后记录失败原因，并根据重试次数进入 `PENDING` 或 `FINAL_FAILED`。
- `GET /notifications/{id}`：查询单条通知状态。
- `GET /notifications?status=&supplierId=`：按状态和供应商查询通知列表。

明确不解决的问题：

- 不做多节点部署。当前文件存储只适合单实例，多个实例同时写同一批文件会有竞争问题。
- 不做复杂鉴权。作业重点是通知可靠投递，第一版默认运行在可信内部网络。
- 不做供应商响应体解析。当前只把 HTTP 2xx 当成功，非 2xx 当失败。
- 不做无限重试。无限重试会让错误数据一直堆积，所以第一版使用最大重试次数。
- 不引入数据库、消息队列、Spring Boot 或第三方 JSON 库。第一版先用最小实现证明思路。

## 整体架构

```text
业务系统
  |
  | POST /notifications
  v
NotificationHttpServer
  |
  v
NotificationService  ----> FileNotificationStore
  |                         |
  |                         +-- data/notifications/notifications.jsonl
  |                         +-- data/notifications/attempts.jsonl
  v
DeliveryWorker
  |
  v
HttpNotificationClient
  |
  v
外部供应商 HTTP(S) API
```

代码结构：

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
```

## 核心设计

### 1. 快速接收，不等待外部供应商

`POST /notifications` 只做校验、去重、保存，然后返回：

- 新通知返回 `202 Accepted`。
- 重复通知返回 `409 Conflict`，并带回已有通知 ID。

这样业务系统不用等待外部供应商响应，主流程不会被供应商拖慢。

### 2. 使用本地追加文件保证重启后可恢复

通知数据写入：

- `data/notifications/notifications.jsonl`
- `data/notifications/attempts.jsonl`

JSONL 就是一行一条 JSON。追加写入的好处是实现简单，崩溃时也更容易保留已经写进去的数据。

服务启动时，`FileNotificationStore` 会重新读取这些文件，把通知状态恢复到内存里。

### 3. 投递语义：至少一次

当前选择的是“至少一次”投递。

大白话：系统会尽量保证通知发出去，但在网络超时、服务重启等极端情况下，外部供应商有可能收到重复请求。因此调用方需要提供 `supplierId + businessReferenceId`，本服务也用这个组合减少重复提交造成的重复投递。

没有选择“刚好一次”，因为 HTTP 对外调用天然很难保证刚好一次：请求可能已经到达供应商，但我们的服务没收到响应。如果强行承诺刚好一次，反而容易误导使用方。

### 4. 失败处理

投递失败包括：

- 连接失败。
- 超时。
- 供应商返回非 2xx 状态码。

失败后处理方式：

- 记录一条 `DeliveryAttempt`。
- 更新通知的 `attemptCount`。
- 保存 `latestFailureReason`。
- 没到最大次数：回到 `PENDING`，等待下一次重试。
- 到达最大次数：标记为 `FINAL_FAILED`。

### 5. 状态流转

```text
ACCEPTED -> PENDING -> DELIVERING -> DELIVERED
ACCEPTED -> PENDING -> DELIVERING -> PENDING
ACCEPTED -> PENDING -> DELIVERING -> FINAL_FAILED
```

当前实现里，通知通过校验后会很快从 `ACCEPTED` 变成 `PENDING`，实际可查询到的常见状态是：

- `PENDING`：等待投递或等待重试。
- `DELIVERING`：正在投递。
- `DELIVERED`：已成功送达。
- `FINAL_FAILED`：达到最大重试次数后仍失败。

## API 示例

### 提交通知

```bash
curl -i -X POST http://localhost:8080/notifications \
  -H 'Content-Type: application/json' \
  -d '{
    "supplierId": "crm",
    "businessReferenceId": "subscription-20260529-0001",
    "targetUrl": "http://localhost:9090/contact-status",
    "method": "POST",
    "headers": {
      "Content-Type": "application/json"
    },
    "body": "{\"contactId\":\"c-1001\",\"status\":\"paid\"}",
    "maxAttempts": 3,
    "retryDelaySeconds": 2
  }'
```

成功响应：

```json
{
  "id": "generated-id",
  "status": "PENDING",
  "duplicate": false
}
```

### 查询单条通知

```bash
curl -s http://localhost:8080/notifications/{id}
```

### 查询通知列表

```bash
curl -s 'http://localhost:8080/notifications?status=PENDING&supplierId=crm'
```

## 运行方式

前置条件：

- JDK 8 或更高版本。

编译：

```bash
scripts/compile.sh
```

运行服务：

```bash
java -cp out com.rcwxx.notification.App --port 8080 --data-dir data/notifications
```

运行测试：

```bash
scripts/test.sh
```

当前自动化测试覆盖：

- 文件存储和重启恢复。
- JSON 编解码。
- 通知提交和重复提交。
- 必填字段校验。
- HTTP API 冒烟测试。
- 后台投递先失败后成功。
- 达到重试上限后的最终失败。
- 按 ID、状态、供应商查询。

## 关键工程决策与取舍

### 为什么第一版不用 Spring Boot？

Spring Boot 能更快搭 HTTP API，但它会带来框架配置、依赖管理和更多工程结构。这个作业的第一版目标是证明通知可靠投递的核心逻辑，所以我选择 JDK 自带的 `HttpServer`。

### 为什么不用数据库？

数据库更适合生产环境里的查询、事务和多实例部署。但第一版只需要单实例 MVP，本地 JSONL 文件已经能满足“保存下来、重启后恢复”的核心要求。

后续如果要上线生产，我会优先把 `FileNotificationStore` 替换成数据库实现，业务层接口可以保持不变。

### 为什么不用消息队列？

消息队列很适合做异步投递，但它会引入额外部署和运维成本。第一版用后台线程轮询本地存储，能先把最核心的流程跑通。

如果未来通知量明显增大，再引入队列会更合适。

### 为什么自己写了简单 JSON 编解码？

作业允许开源库，但当前仓库没有构建工具，也要求第一版不引入第三方依赖。请求结构比较固定，所以先用一个小的 `JsonCodec` 满足 MVP。

生产环境不建议长期手写 JSON 解析，后续应替换为成熟 JSON 库。

## 未来演进

如果流量或复杂度变大，我会按下面顺序演进：

1. 把本地 JSONL 存储换成数据库，支持更可靠的查询、事务和数据保留。
2. 引入消息队列，把接收请求和投递任务彻底拆开。
3. 增加供应商级配置，例如默认重试次数、限流、鉴权 Header 模板。
4. 增加更细的重试策略，例如指数退避（失败越多，等待越久）和死信队列（长期失败的任务集中放到一个地方人工处理）。
5. 增加监控指标和告警，例如待投递数量、最终失败数量、供应商错误率。
6. 做内部鉴权和审计，避免非授权系统提交通知。
7. 支持多实例部署，避免单机故障影响通知投递。

## 当前限制

- 当前实现是单实例。
- 本地文件没有压缩清理，长期运行会增长。
- HTTP 投递超时固定在代码里。
- 没有管理后台，只提供 HTTP 查询接口。
- 没有接入认证鉴权。
- 没有针对不同供应商做限流。

这些限制是为了让第一版保持小而可验证，不把作业做成复杂平台。

## AI 使用说明

见 `docs/AI_USAGE.md`。
