# 内部服务间签名契约（HMAC-SHA256）

> 平台内所有**不走用户 JWT** 的可信通道（审计写入、Agent runtime 调用、支付回调）
> 共用一套 HMAC 签名家族。本文是签名方与验签方共同的契约，任何字段/拼接顺序的
> 变更都是破坏性变更。代码入口：
> `platform/common/web/.../rest/interceptor/RestClientRequestSignatureInterceptor`、
> `platform/audit/.../security/AuditWriteRequestGuard`、
> `platform/agent/.../client/RuntimeRequestSigner`、
> `ecom/payment/.../service/notify/SignedOrderPaidNotifier`。

---

## 1. 三个使用场景

| 通道 | 签名方 | 验签方 | 签名版本 |
|---|---|---|---|
| 审计写入 `POST /sys-audit-log` | 各服务的 `RestClientRequestSignatureInterceptor` | `AuditWriteRequestGuard`（platform-audit） | V2（A 节） |
| Agent runtime 调用 | `RuntimeRequestSigner`（platform-agent） | enterprise/browser runtime（Python） | **V3**（B 节） |
| 订单已支付回调 `POST /api/v1/orders/{orderNo}/pay` | `SignedOrderPaidNotifier`（ecom-payment） | ecom-order-center | 服务间 HMAC 通道 |

## 2. 共享密钥解析（唯一入口）

`InternalSignatureSecretResolver` 按顺序取第一个非空值：

1. `security.signature.app-secrets.internal-service`
2. `API_SECRET_INTERNAL_SERVICE`
3. `security.feign.secret-key`（旧配置兼容）
4. `API_SECRET_INTERNAL_SECRET`（旧环境变量兼容）

- **没有内置兜底值**；空密钥 = 配置错误。platform-audit 的 `AuditWriteSecurityValidator`
  会拒绝用空白/占位密钥启动（审计通道宁可不启动，也不能用仓库里公开的常量保护）。
- 签名方和验签方必须走同一个 resolver，否则全部 403、审计全平台停摆。
- `X-App-Id` 默认 `internal-service`（标识符，不是密钥）。

## 3. 请求头（A 节：审计通道 / 通用）

```
X-Timestamp: 1640995200000        # 毫秒时间戳，±5 分钟时钟窗口
X-Nonce: 550e8400-e29b-...        # UUID，写入端的幂等键
X-Signature: <hex HMAC-SHA256>
X-App-Id: internal-service
```

签名串：

```
signature = HMAC-SHA256(secret, timestamp + nonce + appId + uri + sortedParams)
```

- `uri` 使用**解析后的路径**（矩阵参数剥离、百分号解码、去除末尾斜杠），
  不能直接拿 `getRequestURI()` 比较——`/sys-audit-log;x=1` 曾因此绕过守卫。
- `sortedParams` 为按 key 排序的查询参数。

## 4. B 节：V3（Agent runtime）

V3 在 A 节基础上扩展为 13 个签名字段（换行分隔，Python 端逐字节一致）：

```
method
path
sortedQuery
sha256(body)          # multipart 按原始字节哈希
timestamp
nonce
appId
tenantId
userId
role
tokenHash             # 用户平台 token 的哈希，不传原文
deviceId
idempotencyKey
```

- 固定向量锁定在 `RuntimeRequestSignerTest`；改字段/顺序/编码必须同步改两侧。
- 完整请求头列表与身份委派规则见 [agent-integration](../architecture/agent-integration.md) §4。

## 5. 幂等与重试

- `X-Nonce` 是写入幂等键：platform-audit 的 `sys_audit_log.request_nonce` 唯一索引
  只在非空时生效（migrations/audit_004）。
- **连接级失败**重试恰好一次（~150ms 后），复用同一 nonce；超时不重试。
- Agent 调用的幂等键是 `X-Idempotency-Key`，业务重试必须复用。

## 6. 订单已支付回调的附加约束

- 只认服务间 HMAC 签名（`internal-signature-paths`），必须携带
  `paidAmount`（等于订单 `payableAmount`）与 `transactionId`；不带金额/交易号的旧口径已删除。
- 调用发生在支付事务**提交之后**（`PaymentPaidListener` 的
  `@TransactionalEventListener(AFTER_COMMIT)`），避免"本地回滚但订单已推进"。
- 回调失败只记 `ORDER_PAID_NOT_DELIVERED` + ERROR，不打断支付（钱已到账），由对账补偿。
- 契约由两侧测试锁死：`OrderPaidNotificationContractTest`（支付侧）与
  `OrderCenterPaymentContractTest`（订单侧）。

## 7. 失败语义与指标

| 指标 | 位置 | 含义 |
|---|---|---|
| `security_audit_write_rejected_total` | platform-audit | 验签失败被拒（ERROR 日志含调用方与远端地址） |
| `security_audit_delivery_failed_total` | 各调用方 | 投递失败被吞掉的数量；非 0 表示该路径审计已断 |

验签失败统一 403，响应由 `SecurityErrorResponseWriter` 输出。

## 8. 密钥轮换

- 当前为单一共享密钥，不支持双密钥并行；轮换 = 同时更新所有服务与两个 runtime。
- 轮换窗口内旧密钥请求会全部 403——请安排在发布窗口执行，并观察上述两个指标。
