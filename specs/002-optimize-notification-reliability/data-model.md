# 数据模型：通知可靠性优化

## NotificationRequest

表示业务系统提交的一条外部通知。本次继续沿用现有模型，并收紧默认可靠性规则。

### 字段

- `id`: 服务生成的唯一标识。
- `supplierId`: 外部供应商标识，例如 `ad-system`、`crm` 或 `inventory`。
- `businessReferenceId`: 调用方提供的业务事件标识，用于防重复。
- `targetUrl`: HTTP(S) 目标地址。
- `method`: 对外请求方法，允许值为 `POST`、`PUT`、`PATCH`。
- `headers`: 发送给供应商的请求头。
- `body`: 文本形式的对外请求体。
- `status`: 当前投递状态。
- `createdAt`: 通知被接收的时间。
- `updatedAt`: 通知状态最后变更时间。
- `nextAttemptAt`: 下一次可以尝试投递的时间。
- `lastAttemptAt`: 最近一次尝试投递的时间。
- `attemptCount`: 已经尝试投递的次数。
- `maxAttempts`: 进入最终失败前允许的最大尝试次数，默认值为 `10`。
- `retryDeadlineAt`: 最晚自动重试时间，默认是 `createdAt + 24 小时`。
- `retryDelaySeconds`: 基础重试间隔秒数。
- `latestFailureReason`: 最近一次可读失败原因，没有失败时为空。

### 校验规则

- `supplierId`、`businessReferenceId`、`targetUrl`、`method` 和 `body` 必填。
- `targetUrl` 必须使用 `http` 或 `https`。
- `method` 必须是允许的对外请求方法之一。
- `maxAttempts` 至少为 1，默认不能超过 10。
- 默认自动重试不得超过 24 小时。
- 对于同一供应商和同一业务引用，系统只能保留一个有效通知任务。

## DeliveryAttempt

表示一次向目标地址投递通知的尝试。

### 字段

- `id`: 服务生成的唯一标识。
- `notificationId`: 所属通知标识。
- `attemptNumber`: 从 1 开始的尝试序号。
- `startedAt`: 本次尝试开始时间。
- `finishedAt`: 本次尝试结束时间。
- `outcome`: `SUCCESS` 或 `FAILURE`。
- `responseStatus`: 可用时记录供应商 HTTP 状态码。
- `failureReason`: 超时、连接失败、非成功响应、目标无效或其他投递错误。

### 校验规则

- `notificationId`、`attemptNumber`、`startedAt` 和 `outcome` 必填。
- 同一通知下，`attemptNumber` 必须递增。
- 当 `outcome` 为 `FAILURE` 时，`failureReason` 必填。

## ManualResolution

表示负责人对最终失败或暂停通知采取的一次人工补救动作。

### 字段

- `id`: 服务生成的唯一标识。
- `notificationId`: 被处理的通知标识。
- `operator`: 执行操作的运维或开发负责人标识。
- `action`: 人工动作，允许值为 `RETRY` 或 `MARK_HANDLED`。
- `reason`: 人工处理原因。
- `createdAt`: 人工处理发生时间。

### 校验规则

- `notificationId`、`operator`、`action`、`reason` 和 `createdAt` 必填。
- 只有运维或开发负责人可以创建人工处理记录。
- `RETRY` 只能用于 `FINAL_FAILED` 或暂停状态的通知。
- `MARK_HANDLED` 会保留原失败原因，并记录负责人已确认处理。

## SupplierTarget

表示通知目标供应商。

### 字段

- `supplierId`: 稳定的供应商标识。
- `displayName`: 便于阅读的供应商名称。
- `defaultMaxAttempts`: 供应商默认重试上限，本阶段默认 `10`。
- `defaultRetryDelaySeconds`: 默认重试间隔秒数。

### 校验规则

- `supplierId` 和 `displayName` 必填。
- 默认值必须是正数。
- 本阶段不把供应商配置做成独立后台，只保留模型和演进方向。

## 状态流转

```text
ACCEPTED -> PENDING -> DELIVERING -> DELIVERED
ACCEPTED -> PENDING -> DELIVERING -> PENDING
ACCEPTED -> PENDING -> DELIVERING -> FINAL_FAILED
FINAL_FAILED -> PENDING
FINAL_FAILED -> MANUALLY_HANDLED
```

- `ACCEPTED`: 请求已通过校验并保存。
- `PENDING`: 通知正在等待投递尝试。
- `DELIVERING`: 后台投递任务正在尝试投递。
- `DELIVERED`: 供应商返回成功投递响应。
- `FINAL_FAILED`: 24 小时内失败 10 次，或超过最晚自动重试时间后仍未成功。
- `MANUALLY_HANDLED`: 负责人确认该失败已通过线下方式处理，不再自动重试。

## 关系

- 一条 `NotificationRequest` 可以有零条或多条 `DeliveryAttempt` 记录。
- 一条 `NotificationRequest` 可以有零条或多条 `ManualResolution` 记录。
- 一个 `SupplierTarget` 可以被多条 `NotificationRequest` 引用。
- `supplierId + businessReferenceId` 是防重复投递键。
