# 快速开始：HTTP 通知可靠投递服务

## 目标

验证服务可以接收通知、重试失败投递、避免重复成功投递，并且在重启后继续处理
未完成的通知。

## 前置条件

- JDK 17 或更高版本。
- 第一版不需要数据库、队列、框架或外部依赖。

## 构建

```bash
scripts/compile.sh
```

## 运行服务

```bash
java -cp out com.rcwxx.notification.App --port 8080 --data-dir data/notifications
```

## 运行测试

```bash
scripts/test.sh
```

## 手动冒烟检查

1. 启动一个本地供应商桩服务：第一次请求失败，第二次请求成功。
2. 提交一条通知：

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

预期结果：服务返回 `202 Accepted`，响应里包含 `id` 和一个非最终状态。

3. 查询状态：

```bash
curl -s http://localhost:8080/notifications/{id}
```

预期结果：状态最终变成 `DELIVERED`；如果供应商桩服务先失败一次再成功，
`attemptCount` 至少为 2。

4. 再次提交相同的 `supplierId` 和 `businessReferenceId`。

预期结果：服务返回已有通知，不会造成第二次成功外部投递。

5. 向一个总是失败的目标提交通知，并等待达到重试上限。

预期结果：状态变成 `FINAL_FAILED`，并且能看到 `attemptCount` 和
`latestFailureReason`。

6. 提交一条通知，在投递完成前停止服务，再重新启动并查询状态。

预期结果：无需手动重新提交，待处理通知会继续走向 `DELIVERED` 或
`FINAL_FAILED`。
