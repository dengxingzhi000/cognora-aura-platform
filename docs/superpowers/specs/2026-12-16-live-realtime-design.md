# 直播间实时互动（P0）设计：WebSocket + 独立实时网关

日期：2026-12-16（2026-12-17 批准）
状态：已批准
范围：`ecom/live`（业务服务）、新增 `ecom/live-realtime`（实时网关）、`platform/gateway` 路由与安全、`platform/common/web` 买家豁免路径、前端仓库 `cognora-aura-web`（同期接入）。

实施计划拆分（每个计划独立可交付）：
1. `docs/superpowers/plans/2026-12-17-live-realtime-phase1-ecom-live.md` — `ecom/live` 实时互动后端（票据、事件、治理、点赞、在线、榜单、内部接口）
2. `docs/superpowers/plans/2026-12-17-live-realtime-phase2-gateway.md` — `ecom/live-realtime` 模块、网关路由与安全、部署
3. `docs/superpowers/plans/2026-12-17-live-realtime-phase3-web.md` — `cognora-aura-web` 前端接入、联调与压测

## 1. 意图与为什么

`ecom/live` 目前是「直播电商房间管理系统」：房间生命周期、小黄车快照、礼物打赏（ecom-payment 支付单 + 验签回调）、直播评价、弹幕 `afterId` 轮询都已具备。但买家侧没有实时感，互动也没有基本治理：

- 弹幕、在线人数、点赞、礼物全靠客户端轮询；
- `viewer_count` 只增不减，没有心跳与过期，拿不到真实在线数；`peak_viewer_count` 是同值比较，等于没算峰值；
- 点赞接口无防刷；
- 打赏榜把该房间全部已支付流水读进 Java 内存再聚合。

P0 要把「实时互动 + 互动完整性」补上，并按**大规模**目标设计：单房间万级到数万并发、集群十万级到数十万连接。这决定了不能用「业务服务里挂 SSE」的方案，必须把长连接从 Servlet 业务服务里拆出去。

## 2. 规模假设（验收前提）

- 单房间峰值并发观众：**10,000 – 50,000**；
- 集群同时在线 WebSocket 连接：**100,000 – 500,000**；
- 单实时网关节点目标：**20,000 – 30,000** 连接（按 4C8G 调优后压测校准）；
- 弹幕峰值：单房间 **50–100 条/秒**，大房间允许采样/合并展示；
- 超过上述量级（单房间 10 万+ 或集群 100 万+）需要重新评估：边缘接入、多级 fan-out、专用消息总线。

这些数字写进压测与容量报告；低于此目标视为 P0 未达标，高于此目标触发架构重审。

## 3. 目标

1. 买家侧实时通道：弹幕、礼物提示、点赞总数、在线人数、房间状态、商品讲解状态由服务端推送。
2. 真实在线人数：连接即在线，断开即减，峰值正确。
3. 互动治理：弹幕频率限制、敏感词拦截、点赞频率限制、连接数上限。
4. 打赏榜改为数据库聚合查询。
5. 旧轮询接口继续可用；WebSocket 不可用时前端自动降级到轮询。
6. 后端、实时网关、前端同期交付并做联调与压测。

## 4. 非目标

- RTMP/SRT 推流、HLS/HTTP-FLV/WebRTC 拉流、转码、CDN、流密钥、推流状态回调。
- 订单归因（`room_id`/`live_product_id` 写入订单）、`sold_count` 回写、直播 GMV、优惠券/秒杀/福袋、主播分成结算。
- 关注/粉丝团、开播提醒（platform-notify）、房管/禁言/踢人、举报、连麦 PK、直播广场/推荐、回放切片、AI 审核。
- 聊天历史永久化策略（保留清理放到 P2）。

## 5. 关键取舍：WebSocket + 独立实时网关

**选择：独立部署的 `ecom-live-realtime`（Spring WebFlux / Netty WebSocket）+ `ecom-live` 继续做业务与事件源。**

为什么不是「ecom-live 挂 SSE / WebSocket」：

- 单房间数万、集群数十万连接，长连接数量与业务线程池、GC、部署节奏强耦合；业务服务扩缩容会成片断线。
- Servlet 异步 I/O 的连接密度与背压能力弱于 Netty；SSE 还需要额外的连接注册表与写线程池治理。
- 独立网关可以单独扩容、单独灰度、单独限流，故障域与业务隔离。

为什么不是先 SSE：

- 规模目标下，SSE 的「业务服务持有连接」模型不成立。
- WebSocket 双向通道更适合后续的连麦信令、点赞连击、客户端回执。

代价：

- 多一个可部署服务、一套网关路由与鉴权（短时票据）、一套压测与容量治理。
- 浏览器 WebSocket 不能带 `Authorization` 头，必须用一次性票据换连接；网关需要为 WS 路径开一个「不走平台 JWT、只认票据」的入口（见 §9）。

## 6. 架构总览

```
买家浏览器（cognora-aura-web）
  │ 1. POST /ecom-live/api/v1/live/rooms/{id}/ws-ticket   （JWT，拿一次性票据）
  │ 2. GET  /ecom-live-realtime/ws?ticket=...&roomId=...  （WebSocket Upgrade）
  │ 3. HTTP：历史消息、点赞、打赏、评价、商品点击（现有接口）
  ▼
platform-gateway
  ├─ /ecom-live/**            → lb://ecom-live        （现有，JWT + 受众 + 豁免）
  └─ /ecom-live-realtime/**   → lb:ws://ecom-live-realtime （新增，只对 /ws 放行票据）
  ▼
ecom-live-realtime（WebFlux/Netty，无 DB）
  ├─ TicketHandshake → Redis GETDEL 校验
  ├─ RoomSubscriptionRegistry → 按房间订阅 Redis 频道
  ├─ LocalConnectionRegistry → 本节点连接/房间计数
  ├─ Fanout → 每连接有界发送队列 + 慢客户端关闭
  ├─ UpstreamForwarder → 带 HMAC 调用 ecom-live 的内部写接口
  └─ PresenceReporter → 每 5s 上报本节点在线数
  ▼
Redis
  ├─ Pub/Sub：live:events:{tenant}:{room}
  ├─ 票据：live:ws:ticket:{ticket}
  ├─ presence / peak / like 计数
  ▼
ecom-live（Servlet，业务服务）
  ├─ 房间/商品/打赏/评价/榜单（现有）
  ├─ 内部写接口：弹幕持久化 + 限流 + 敏感词
  ├─ 事件发布：LiveEventBroadcaster → Redis PUBLISH
  ├─ presence 汇总 + 定时回写 DB
  └─ 打赏支付回调（现有，afterCommit 发事件）
```

## 7. 组件与部署

### 7.1 新增 `ecom/live-realtime`

- Maven：`ecom/pom.xml` 增加 `<module>live-realtime</module>`；artifact `ecom-live-realtime`；包 `com.cognora.ecom.live.realtime`。
- 技术栈：`spring-boot-starter-webflux`、`spring-boot-starter-data-redis-reactive`、`spring-boot-starter-actuator`、Nacos discovery；**不引入** Dubbo、MyBatis、Servlet。
- 端口：**8310**（8301–8309 已占用；8310 空闲，需同步 `check_port_conflicts.py` 与端口表）。
- 部署：docker-compose `ecommerce` profile、k8s Deployment/Service、CI 镜像矩阵（16 → 17 个服务）。
- 配置：`NACOS_SERVER`、`REDIS_*`、`API_SECRET_INTERNAL_SERVICE`、`cognora.live.realtime.*`。

### 7.2 `ecom/live` 改动

| 模块 | 现状 | P0 改动 |
|---|---|---|
| `LiveRoomController` | CRUD、开播/下播、`/view`、`/like` | 新增 `POST /rooms/{id}/ws-ticket`；`/view` 改为 presence 兼容端点 |
| `LiveMessageController` | 轮询、发送 | 返回 `LiveMessageView`；新增内部写接口（HMAC）供实时网关调用 |
| `LiveTipController` | 打赏、榜单、回调 | 榜单 SQL 聚合；支付成功后广播礼物消息 |
| `LiveProductController` | 小黄车、讲解 | 讲解切换广播 `product-pin` |
| `LiveRoomServiceImpl` | 计数器直接写 DB | presence 汇总、点赞 Redis 计数、定时回写、开播/下播事件 |
| `LiveTipServiceImpl.rank` | Java 内存聚合 | Mapper `GROUP BY` |
| `LiveEventBroadcaster` | 无 | 新增：Redis PUBLISH（事件源） |
| `ApiAccessControlProperties` | 买家直播豁免 | 增加 `ws-ticket`、内部写接口（HMAC） |

### 7.3 `platform/gateway` 改动

- 新增路由：

```yaml
- id: ecom-live-realtime-ws
  uri: lb:ws://ecom-live-realtime
  predicates:
    - Path=/ecom-live-realtime/**
  filters:
    - StripPrefix=1
  order: -1
```

- `GatewaySecurityConfig`：只对 `/ecom-live-realtime/ws`（含子路径）`permitAll`；票据由实时网关校验。其余路径仍需 JWT。
- `ApiSignatureFilter` 白名单：`/ecom-live-realtime/**`（浏览器无法计算平台 HMAC）。
- 受众策略：WS 路径是 `permitAll`，不走 `AudienceAuthorizationManager`；票据里带 `audience`/租户/用户，实时网关负责校验。
- 买家 HTTP 路径加入 `mall-allowed-paths`（沿用现有直播买家端点）：
  - `/ecom-live/api/v1/live/rooms/*/detail`
  - `/ecom-live/api/v1/live/rooms/*/ws-ticket`
  - `/ecom-live/api/v1/live/rooms/*/messages`
  - `/ecom-live/api/v1/live/rooms/*/view`
  - `/ecom-live/api/v1/live/rooms/*/like`
  - `/ecom-live/api/v1/live/rooms/*/reviews`
  - `/ecom-live/api/v1/live/rooms/*/reviews/*`
  - `/ecom-live/api/v1/live/rooms/*/tips`
  - `/ecom-live/api/v1/live/rooms/*/tips/rank`
  - `/ecom-live/api/v1/live/tips/*`
  - `/ecom-live/api/v1/live/live-products/*/click`
  - `/ecom-live/api/v1/live/gift-catalog`
- 注意：`/ecom-live/api/v1/live/tips/*` 会匹配管理端 `/tips/page`。受众策略放行后，服务端 `ApiAccessControlFilter` 仍会用 `exemptPathExclusions` 要求 `live:tip:page`，商城令牌在服务端得到 403（双层防护下的预期行为）。

## 8. 协议契约

### 8.1 票据：`POST /api/v1/live/rooms/{roomId}/ws-ticket`

- 鉴权：JWT + 租户；买家自助，无权限码（加入 `exemptPaths`）。
- 响应：`{ticket, expiresIn, wsPath}`。
  - `ticket`：32 字节随机串（base64url），**60 秒**有效、**一次性**。
  - `wsPath`：`/ecom-live-realtime/ws?roomId={roomId}`（前端拼 `wss://<gateway-host>`）。
- Redis：`live:ws:ticket:{ticket}` = `{tenantId, userId, roomId, exp}`，TTL 60s；实时网关用 `GETDEL` 原子消费。
- 票据不存 `audience`：只有买家 WS 一个入口，管理台与商城令牌都可观看；受众策略在签发票据时已由网关强制，票据只绑定租户/用户/房间。
- 只允许 `LIVE` / `PENDING` 房间取票（`PENDING` 用于预约进入，连接后等待开播事件？**P0 简化：只允许 `LIVE` 房间取票**；`PENDING` 前端轮询详情）。

### 8.2 连接：`GET /ecom-live-realtime/ws?ticket=...&roomId=...`

握手校验（实时网关）：

1. `Origin` 在允许列表（`cognora.live.realtime.allowed-origins`）。
2. `GETDEL live:ws:ticket:{ticket}` 存在且未过期。
3. 票据 `roomId` 与查询参数一致、未过期。
4. 用户连接数上限：每用户每房间 ≤ 3，每用户全站 ≤ 10（本节点计数；跨节点可选 Redis 计数，P0 只做本节点 + 票据一次性）。
5. 房间存在且 `LIVE`（实时网关不查 DB：票据签发时已校验，房间结束由事件通知）。

失败：握手阶段返回 `401/403`；已升级的连接用关闭码：

| 关闭码 | 含义 |
|---|---|
| `4401` | 票据无效/过期/已使用 |
| `4403` | Origin/房间/受众不允许 |
| `4404` | 房间不存在或已结束 |
| `4429` | 频率/连接数超限 |
| `1013` | 服务端过载/重启，客户端应退避重连 |

### 8.3 消息帧（JSON 文本）

所有帧统一为 `{ "type": "<帧类型>", "data": { ... } }` 信封（`data` 是下表「字段」列描述的对象），以免
`message` 帧的帧类型与消息本身 `data.type`（`CHAT`/`GIFT`/`SYSTEM`/`PRODUCT`）重名。`ready.data` 另含
`sampleEvery`（1 表示不采样，N 表示大房间弹幕按 1/N 下发）。

服务端 → 客户端：

| type | 字段 | 说明 |
|---|---|---|
| `ready` | `roomId, online, serverTime, instanceId` | 连接建立后发送 |
| `message` | `id, roomId, userId, nickname, content, type, productId, createdAt, clientMsgId?` | 弹幕/礼物/系统/商品；`id` 为 `live_message.id`（字符串）；`clientMsgId` 仅在 WS 上行转发的弹幕事件上回显，用于乐观 UI 对账 |
| `viewer-count` | `online, peak` | 节流：同房间最多 5 秒一次 |
| `like` | `total` | 节流：同房间最多 1 秒一次 |
| `room-status` | `status, startedAt, endedAt` | 开播/下播 |
| `product-pin` | `linkId, productId, pinned` | 讲解切换 |
| `pong` | `serverTime` | 心跳回应 |
| `error` | `code, message, clientMsgId?` | 上行失败（限流/敏感词/房间结束） |

客户端 → 服务端：

| type | 字段 | 说明 |
|---|---|---|
| `chat` | `content, clientMsgId` | 发弹幕；`clientMsgId` 用于去重与错误回执 |
| `ping` | `clientTime?` | 应用层心跳，25 秒一次；服务端 60 秒无帧则关闭 |

**游标与补洞**：WebSocket 只负责「实时」；历史与断线补洞走 HTTP。客户端连接前先 `GET /rooms/{id}/messages?limit=50` 取最近消息；重连时用 `GET /rooms/{id}/messages?afterId=<lastMessageId>` 补齐，再开始消费 WS 帧。WS 帧的 `message.id` 用于去重与排序，不承诺严格顺序。

### 8.4 上行转发

实时网关收到 `chat` 后：

1. 本节点令牌桶限流（1 条/2 秒、20 条/分钟；可配）；超限回 `error {code:"RATE_LIMITED", clientMsgId}`。
2. 帧大小 ≤ 8KB；超出关闭连接（`4429`）。
3. 带 HMAC 调用 `ecom-live` 内部接口 `POST /api/v1/live/rooms/{roomId}/messages/internal`：
   - Header：`X-Timestamp`、`X-Nonce`、`X-App-Id`、`X-Signature`（HMAC-SHA256，复用平台服务间签名规范）。
   - Header 另带 `X-Tenant-Id`（TenantFilter 的权威租户来源）。
   - Body：`{userId, nickname, content, clientMsgId}`。
   - 注意：平台现有的服务间 HMAC 规范（`InternalSignatureCanonicalizer`）只签
     `timestamp + nonce + appId + uri + sorted query`，**不签 body**。调用方能通过验签
     即证明其持有共享密钥、是受信内部服务，因此 body 身份字段可信；真实网关侧不要
     把该端点暴露给浏览器（只有 `/ecom-live-realtime/ws` 对外）。
4. `ecom-live` 再做 Redis 限流 + 敏感词 + 持久化；失败时返回稳定错误码，实时网关转成 `error` 帧。
5. 成功：`ecom-live` 发布 `MESSAGE` 事件到 Redis，事件载荷回显 `clientMsgId`，实时网关订阅后广播（含发送者本人，客户端按 `clientMsgId` 做乐观 UI 对账）。

## 9. 安全

- **票据**：60 秒、一次性、绑定 `tenantId/userId/roomId`；`GETDEL` 消费；不在 URL 里放 JWT。
- **Origin 白名单**：`cognora.live.realtime.allowed-origins`（生产只允许商城域名）。
- **连接上限**：每用户每房间 3、每用户全站 10（本节点）；同一票据不能复用。
- **房间/租户隔离**：订阅 key、事件载荷、票据都带 `tenantId`；实时网关不跨租户复用连接。
- **内部调用**：实时网关 → ecom-live 必须带服务间 HMAC；`/messages/internal` 登记在 `internalSignaturePaths`，不挂 `@PreAuthorize`，不暴露给浏览器（网关路由只放行 `/ecom-live-realtime/ws`，业务路径 `/ecom-live/**` 仍走 JWT）。
- **降级**：票据服务（Redis）不可用时拒绝新连接（fail-closed），已有连接继续；实时网关重启时客户端退避重连。
- **审计**：开播/下播/删除房间仍走现有 `@AuditLog`；实时网关只记录连接/限流/发布失败指标，不写业务审计。

## 10. 事件与数据流

事件模型（`ecom-live`）：

```java
record LiveEvent(
    String eventId,          // UUID，内部去重/日志
    String type,             // MESSAGE / VIEWER_COUNT / LIKE / ROOM_STATUS / PRODUCT_PIN
    String tenantId,
    Long roomId,
    Instant occurredAt,
    Object payload
) {}
```

- `LiveEventBroadcaster.publish(event)` → `PUBLISH live:events:{tenant}:{room}` JSON。
- 事件 ID 只用于日志/去重；WS 消息的游标是 `live_message.id`。
- 发布失败：`log.warn` + `live.events.publish.failures`，不影响业务事务。
- 订阅方：`ecom-live-realtime` 的 `RoomSubscriptionRegistry`，按本节点有连接的房间动态 `SUBSCRIBE`，最后一个连接断开时 `UNSUBSCRIBE`。

事件产生点：

| 事件 | 产生位置 | 时机 |
|---|---|---|
| `MESSAGE` | `LiveMessageServiceImpl.post` / 内部写接口、`LiveTipServiceImpl.markPaid` | 持久化成功后（打赏用 `afterCommit`） |
| `VIEWER_COUNT` | `LivePresenceService`（读实时网关上报） | 在线数变化且距上次广播 ≥ 5s |
| `LIKE` | `LiveRoomServiceImpl.like` | 计数成功后，节流 1s |
| `ROOM_STATUS` | `startRoom` / `endRoom` | 状态更新提交后 |
| `PRODUCT_PIN` | `LiveProductServiceImpl.pin` | 更新提交后 |

## 11. Redis 键与脚本

所有 key 前缀 `live:`，均包含 `tenantId`。

| Key | 类型 | TTL | 用途 |
|---|---|---|---|
| `live:ws:ticket:{ticket}` | STRING | 60s | 一次性连接票据 |
| `live:events:{tenant}:{room}` | Pub/Sub | — | 房间事件频道 |
| `live:presence:{tenant}:{room}` | ZSET | 1h | member=nodeId，score=该节点本地连接数 |
| `live:presence:beat:{tenant}:{room}:{node}` | STRING | 15s | 节点存活心跳 |
| `live:online:{tenant}:{room}` | STRING | 1h | 在线总数（快速读） |
| `live:peak:{tenant}:{room}` | STRING | 24h | 峰值 |
| `live:like:total:{tenant}:{room}` | STRING | 24h | 实时点赞总数 |
| `live:like:rate:{tenant}:{room}:{user}` | STRING | 60s | 点赞固定窗口 |
| `live:chat:rate:{tenant}:{room}:{user}` | STRING | 60s | 弹幕分钟窗口 |
| `live:chat:last:{tenant}:{room}:{user}` | STRING | 2s | 弹幕最短间隔 |
| `live:active:rooms` | SET | 无 | 回写任务扫描 |
| `live:like:dirty` | SET | 无 | 有未回写点赞的房间 |
| `live:viewer:bcast:{tenant}:{room}` | STRING | 5s | 在线数广播节流 |
| `live:like:bcast:{tenant}:{room}` | STRING | 1s | 点赞广播节流 |

Lua 脚本（`ecom/live/src/main/resources/lua/live/`）：

1. `chat_rate_limit.lua`：`INCR` + `PEXPIRE` 分钟窗口；`SET NX PX` 最短间隔；返回允许/超限。
2. `like_rate_limit.lua`：`INCR` + `PEXPIRE`；未超限 `INCR` 总数；返回总数或 `-1`。
3. `presence_report.lua`（实时网关侧）：`ZADD` 节点计数、`EXPIRE` 心跳、清理过期节点、返回在线总数。

`ecom-live` 用 `StringRedisTemplate`；实时网关用 `ReactiveStringRedisTemplate`。脚本加载失败启动失败（fail fast）。

## 12. 规模、背压与热点

- **节点容量**：单节点目标 2–3 万连接；水平扩容，不依赖 sticky（房间订阅按节点本地连接动态建立）。
- **Fan-out**：每个节点只订阅「本节点有观众的房間」；事件到达后写入每连接有界队列（默认 256 帧），队列满/写超时（2s）关闭慢客户端（`1013`/直接 close），不阻塞房间内其他人。
- **大房间采样**：单房间连接数超过阈值（默认 10,000）时，`MESSAGE` 类型按 `1/N` 采样下发（可配），`viewer-count`/`like`/`room-status`/`product-pin` 全量；采样率在 `ready` 帧告知客户端。礼物/系统消息不采样。
- **点赞热 key**：`like` 计数在 `ecom-live` 实例内先本地聚合（200ms 批量 `INCRBY`），响应返回「Redis 总数 + 本地未刷新增量」的近似值；下播强制回写。避免单房间每秒数万次 `INCR` 打爆一个 key。
- **弹幕热 key**：限流 key 是 per-user，天然分散；房间级广播用 Pub/Sub 频道，不落库。
- **Redis 容量**：Pub/Sub 不持久化；presence/计数为小对象；票据 60s 自动过期。
- **压测（P0 交付物）**：`scripts/perf/live-realtime/` 提供 WebSocket 压测脚本（k6 或 websocket-bench），至少覆盖：
  - 单房间 1 万 / 3 万 / 5 万连接；
  - 50/100 条/秒弹幕下的 fan-out 延迟（p99 < 200ms）；
  - 断线重连风暴（1 万连接同时重连，2 分钟内恢复）；
  - 实时网关滚动重启（连接迁移/重连）。
- **消息总线阈值**：Redis Pub/Sub 在目标量级内保留；若单房间事件速率或集群 fan-out 超过 Redis 单分片能力（压测给出数字），切换 Kafka（已有基础设施），事件模型不变。

## 13. 在线人数、峰值与点赞回写

- 实时网关每 5 秒把本节点在房间内的连接数写入 `live:presence:{tenant}:{room}`（ZSET，member=nodeId），并续期 `live:presence:beat:*`。
- `ecom-live` 读取时清理过期节点（`presence_report.lua` 或读取前 `ZREMRANGEBYSCORE` + 心跳 key 校验），求和得到在线数；写入 `live:online` 供快速读。
- 在线数变化且距上次广播 ≥5s → 发布 `VIEWER_COUNT`；`ecom-live` 每 30 秒把 `viewer_count` 回写为当前在线、峰值 `GREATEST(peak_viewer_count, 在线)`。
- `endRoom`：发布 `room-status=ENDED`；强制回写峰值/点赞；清 presence；`viewer_count=0`；实时网关收到 ENDED 后广播并关闭该房间连接、退订。
- `startRoom`：`viewer_count=0`；用 DB `peak_viewer_count`/`like_count` 初始化 Redis；清 presence；加入 `live:active:rooms`。
- 降级：Redis 不可用时在线数显示 0（`degraded`），不回退读 DB；点赞降级为直接 DB `like_count + 1`；弹幕限流 fail-open，敏感词仍生效；打赏榜 SQL 不依赖 Redis。

## 14. 互动治理

- 实时网关：每连接令牌桶（1 条/2s、20 条/分钟）、帧大小 8KB、连接数上限、慢客户端关闭。
- `ecom-live`：Redis 限流（同口径，防绕过实时网关）、敏感词（启动加载 `cognora.live.moderation.blocked-words`）、长度 ≤500、控制字符清理。
- 超限错误码：`RATE_LIMITED`、`MESSAGE_BLOCKED`、`ROOM_NOT_LIVE`、`FRAME_TOO_LARGE`。
- 点赞：每用户每房间每分钟 30 次（Redis），超限静默忽略或返回 429（前端按 429 处理）。

## 15. 打赏榜

响应结构不变，实现改为 Mapper 聚合：

```sql
SELECT user_id, SUM(amount) AS total_amount, SUM(quantity) AS quantity, COUNT(*) AS tip_count
FROM live_tip
WHERE room_id = ? AND status = 'PAID'
GROUP BY user_id
ORDER BY total_amount DESC
LIMIT ?
```

租户条件由 `TenantInterceptor` 追加；现有索引 `(tenant_id, room_id, status, created_at)` 覆盖过滤条件。

## 16. 前端工作流（`cognora-aura-web`，同期交付）

- 新增 `useLiveRoomSocket`（或 `features/ecommerce/lib/live-socket.ts`）：
  - 取票：`POST /ecom-live/api/v1/live/rooms/{id}/ws-ticket`（现有 axios 客户端，带 JWT/租户）。
  - 连接：`new WebSocket(wsUrl)`；指数退避重连（1s→2s→4s→…→30s，带抖动）。
  - 重连补洞：连接前/重连后 `GET /rooms/{id}/messages?afterId=<lastMessageId>`，按 `id` 去重、排序后再合并 WS 帧。
  - 心跳：25 秒 `ping`，60 秒无 `pong` 视为断线。
  - 降级：WS 连续失败 3 次或 `LIVE_REALTIME` 开关关闭时，回退现有轮询（`messages?afterId` + 定时详情刷新），并在 UI 标记「实时连接已降级」。
  - 发送：弹幕走 WS `chat`；失败/超时回退 HTTP `POST /messages`；用 `clientMsgId` 做乐观 UI 对账。
  - 点赞：继续走 HTTP `POST /like`（后端节流），SSE/WS 的 `like` 事件只更新总数。
- 页面：买家 `/shop/live/{id}`（`shop-live-room.tsx`）接新客户端；管理端 5 个薄壳页不改。
- 测试：Vitest 覆盖重连/去重/降级 reducer；Playwright 增加「实时弹幕/断线重连/降级轮询」用例。
- 配置：`NEXT_PUBLIC_LIVE_REALTIME`（开关）、`NEXT_PUBLIC_LIVE_WS_BASE`（默认从 API base 推导）。
- 发布顺序：后端/实时网关 → 网关路由 → 前端；前端可在旧轮询模式运行，开关打开后切实时。

## 17. 可观测性

实时网关：

| 指标 | 类型 | 说明 |
|---|---|---|
| `live.realtime.connections` | Gauge | 本节点连接数（按房间 tag） |
| `live.realtime.rooms` | Gauge | 本节点订阅房间数 |
| `live.realtime.fanout.latency` | Timer | 事件到写出的延迟 |
| `live.realtime.slow_client` | Counter | 背压关闭连接数 |
| `live.realtime.upstream.failures` | Counter | 转发 ecom-live 失败 |
| `live.realtime.ticket.rejected` | Counter | 票据无效/过期/复用 |
| `live.realtime.sampled` | Counter | 大房间采样丢弃的弹幕数 |

`ecom-live`：

| 指标 | 类型 |
|---|---|
| `live.events.published` / `live.events.publish.failures` | Counter |
| `live.ratelimit.rejected` / `live.moderation.blocked` | Counter |
| `live.presence.flush` | Timer |
| `live.like.hotkey.batch` | Timer/Counter |

日志：连接/断开、票据拒绝、限流、敏感词、发布失败都带 `roomId`、`userId`（脱敏）、`traceId`；不打印消息内容与 token。

## 18. 测试与验收

- 后端单测（Mockito，CI 不启动上下文）：
  - `LivePresenceServiceTest`、`LiveRateLimiterTest`、`LiveModerationServiceTest`、`LiveEventBroadcasterTest`、`LiveTipServiceImplTest`（rank/afterCommit）、`LiveRoomServiceImplTest`（view/like/事件）、`LiveMessageView` 契约。
- 实时网关单测：
  - 票据校验（有效/过期/复用/房间不匹配）、连接上限、订阅注册/退订、背压关闭、采样阈值、上行转发签名。
- 集成测试（本地/预发，非 CI）：
  - 两个实时网关节点 + 网关 + Redis：A 连节点 1、B 连节点 2，弹幕/点赞/在线数互通；杀节点 1，B 无感重连。
  - 房间结束：广播 ENDED、连接关闭、退订、DB 回写。
- 压测：§12 的场景与 SLO；输出容量报告（单节点连接数、CPU/内存、fan-out 延迟、Redis 指标）。
- 前端：Vitest + Playwright；至少覆盖重连、补洞、降级、乐观 UI。
- 安全验收：票据一次性、过期、房间/租户不匹配、Origin 拒绝、连接上限、内部接口无签名拒绝、商城令牌访问管理端 403。

## 19. 兼容与发布

- 旧轮询接口全部保留；WebSocket 是新增通道，前端可灰度。
- `POST /rooms/{id}/view` 语义调整为「presence 兼容端点」：保留返回 `int`，内部返回当前在线（无 WS 的降级客户端也能工作）。
- 无需数据库迁移；无需权限种子变更（买家端点豁免，管理端点未变）。
- 开关：`cognora.live.realtime.enabled`（实时网关）、`NEXT_PUBLIC_LIVE_REALTIME`（前端）。
- 发布顺序：`platform-common-web`（豁免/内部签名路径）→ `ecom-live`（票据 + 事件 + 内部写接口）→ `ecom-live-realtime` → 网关路由/安全 → 前端。
- 回滚：关闭前端开关即可回到轮询；实时网关可独立下线，不影响 HTTP 业务。

## 20. 我做的决定（builder calls）

1. **独立 WebSocket 实时网关**（`ecom/live-realtime`），不把长连接放进 `ecom-live` 或 `platform-gateway`；理由见 §5。
2. **短时一次性票据**换连接，不放 JWT 进 URL；票据由 `ecom-live` 签发、实时网关 `GETDEL` 消费。
3. **WebSocket 只做实时，历史/补洞走 HTTP**；不在实时网关做消息回放，降低状态复杂度。
4. **每节点动态订阅房间频道**，不依赖 sticky；Redis Pub/Sub 作为 P0 总线，压测超阈值再换 Kafka（事件模型不变）。
5. **大房间弹幕采样**（>1 万连接），礼物/系统/房间状态不采样；采样率在 `ready` 帧告知。
6. **在线人数按连接计数**（非 HTTP 心跳），实时网关每 5 秒上报节点计数；`viewer_count` 语义调整为当前在线，峰值/点赞 lifetime。
7. **点赞本地聚合 + 批量 INCRBY**，降低单房间热 key；返回近似总数。
8. **限流双保险**：实时网关内存令牌桶 + `ecom-live` Redis Lua；敏感词只在 `ecom-live` 执行。
9. **内部写接口 HMAC**，身份字段在签名 body 内；不新增对浏览器的公开写路径。
10. **不新增数据库表/列**；presence/票据/计数全在 Redis；无 Flyway 迁移。
11. **前端同期交付**：WS 客户端、重连、补洞、降级、Vitest/Playwright；跨仓库发布顺序见 §19。

## 21. 留给实现者的空间

- 实时网关的 WebFlux/Netty 具体实现（`WebSocketHandler` vs 原生 Netty）；只要满足协议与背压要求。
- 每连接队列大小、采样阈值、心跳间隔、重连退避参数的默认值（配置项已列出）。
- presence 汇总的具体 Lua/命令组合；只要保证过期节点被清理、在线数不长期漂移。
- 内部签名工具在实时网关侧的实现方式（复用 `platform/common` 的 HMAC 规范）。
- 压测工具选型（k6 / websocket-bench）。
- 前端 socket 状态机与 store 的组织方式。

## 22. 已确认的假设（2026-12-17）

1. **规模数字**：按「单房间 1–5 万、集群 10–50 万、单节点 2–3 万」设计并压测校准。
2. **部署形态**：`ecom-live-realtime` 作为本仓库新模块 `ecom/live-realtime`。
3. **前端仓库**：由实施方克隆 `cognora-aura-web` 到 `D:\ProgramProject\cognora-aura-web` 并同期接入；联调与压测在 Phase 3 完成。
