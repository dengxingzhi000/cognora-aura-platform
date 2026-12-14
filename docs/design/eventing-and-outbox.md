# 事件驱动与 Transactional Outbox

> 平台有两类"事件"：进程内 Spring 事件（`DomainEventPublisher`）和**可靠跨服务事件**
> （Transactional Outbox → Kafka）。本文覆盖后者的落地机制、消息清单与事务边界约定。
> 代码：`platform/common/integration/`（outbox、messaging、events、sync）；
> 表结构：`scripts/db/microservices/022_outbox_event.sql`。

---

## 1. 两层事件模型

| 层 | 机制 | 适用 |
|---|---|---|
| 进程内 | `DomainEventPublisher` / `SpringDomainEventPublisher`（Spring `ApplicationEvent`） | 同 JVM 内的解耦（如 `PaymentPaidListener` 的 AFTER_COMMIT 回调） |
| 跨服务 | Outbox 表 + 轮询发布到 Kafka（at-least-once） | 任何"业务写成功就必须送达"的事件 |

**不要**在业务事务内直接 `kafkaTemplate.send()`——事务回滚但消息已发出，是不可修复的不一致。

## 2. Outbox 机制

### 2.1 写入

- 业务代码在 `@Transactional` 边界内调用 `OutboxService`；outbox 行与聚合变更
  **同一个本地事务**提交（`outbox_event` 表，`status='PENDING'`）。
- 行字段：`event_type / aggregate_type / aggregate_id / payload(jsonb) / tenant_id /
  retry_count / max_retries(默认 5) / next_retry_at / published_at / last_error`。

### 2.2 发布

`OutboxPoller`（`@Scheduled(fixedDelayString = "${outbox.poll-interval-ms:1000}")`）：

1. `SELECT ... WHERE status='PENDING' ORDER BY created_at LIMIT n FOR UPDATE SKIP LOCKED`
   ——并发实例不会重复领取。
2. 包装成 CloudEvents 风格的 `MessageEnvelope`（`id / type / source / specversion / data`）。
3. `KafkaMessagePublisher.send(topic, aggregateId, envelope)`；**kafka key = aggregateId**，
   保证同一聚合的事件在分区内有序。
4. 成功置 `PUBLISHED`；失败累计 `retry_count` 并按 `next_retry_at` 重试，超过
   `max_retries` 留 `last_error` 供排查。

### 2.3 Topic 约定

- 默认：`cognora.<aggregate_type 小写>`（如 `cognora.order`、`cognora.payment`）；
  无法归类时落 `cognora.events`。
- 消费方必须**幂等**（at-least-once）；tenant_id 在 envelope 与行上都有，消费端须恢复租户上下文。

## 3. 消费者清单（当前代码）

| 消费者 | 模块 | 触发源 |
|---|---|---|
| `NotificationRequestListener`、`OrderEventNotificationListener` | platform-notify | Kafka |
| `KafkaDataSyncConsumer` | platform/common/integration | Kafka（数据同步） |
| `UserLoginEventConsumer` | platform/common/integration | **RabbitMQ**（amqp） |
| `ProductSyncConsumer` | platform-product | Kafka |
| `StatusDictCacheEventListener` | platform-system | Kafka（字典缓存失效） |
| `ReplenishmentConvertedConsumer` | scm-purchase | Kafka |
| `OdsIngestConsumer` | ecom-analytics | Kafka（ClickHouse ODS 入湖） |

新增消费者时：幂等键建议用 `envelope.id`；不要在消费端再发同 topic 消息（成环）。

## 4. 关键事务边界：订单已支付

```
ecom-payment 支付本地事务 ──提交──▶ PaymentPaidListener
                                    (@TransactionalEventListener(AFTER_COMMIT))
                                      └─ SignedOrderPaidNotifier（HMAC 签名）
                                           └─ POST /api/v1/orders/{orderNo}/pay
```

- 用事件而非事务内直调：本地支付事务回滚时，订单绝不会被推进。
- 回调失败：只记 `ORDER_PAID_NOT_DELIVERED` + ERROR（钱已到账，不打断支付），
  由对账补偿；契约由两侧 ContractTest 锁死（详见签名契约文档 §6）。

## 5. 设计约束

1. Outbox 只在**拥有数据库**的服务里生效；共用库的服务各自写自己的表。
2. payload 里不放大对象，放"事件够用"的快照 + 聚合 id。
3. 重试耗尽的事件不会自动重播；需要时用 `outbox_event` 行手工重置 `status='PENDING'`
   并清 `next_retry_at`（运维操作，先查 `last_error`）。
