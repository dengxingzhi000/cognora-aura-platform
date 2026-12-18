# 直播间实时互动 Phase 2：ecom-live-realtime 与网关/部署 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 新增独立的 WebFlux/Netty 实时网关 `ecom-live-realtime`（端口 8310），消费 Redis Pub/Sub 事件并向浏览器扇出；实现一次性票据握手、连接/房间注册与背压、上行 `chat` 限流与 HMAC 转发、presence 上报；接通 `platform-gateway` 的 `/ecom-live-realtime/**` WebSocket 路由与 `permitAll`，并完成部署/CI 产物。

**Architecture:** `ecom-live-realtime` 无数据库、不依赖 `platform-common-*`（它们会拉入 Servlet/MyBatis 与 WebFlux 冲突）。票据由 `ecom-live`（Phase 1）写入 Redis，实时网关用 `ReactiveStringRedisTemplate.opsForValue().getAndDelete` 原子消费；事件来自 `live:events:{tenant}:{room}`；上行 `chat` 经内存令牌桶后带服务间 HMAC 调 `POST /api/v1/live/rooms/{roomId}/messages/internal`，结果由事件广播回来。presence 每 5s 用 Lua 写本节点在房间的 ZSET 计数与心跳 key。

**Tech Stack:** Java 21、Spring Boot 4.1.2、Spring WebFlux（Reactor Netty WebSocket）、`spring-boot-starter-data-redis-reactive`（`ReactiveStringRedisTemplate` + `ReactiveRedisMessageListenerContainer` + `DefaultRedisScript`）、Spring Cloud LoadBalancer + Nacos Discovery、Jackson、Micrometer、JUnit 5 + Mockito + Reactor `StepVerifier`（不启动 Spring 上下文）。

**Spec:** `docs/superpowers/specs/2026-12-16-live-realtime-design.md`（已批准，2026-12-17；帧信封 `{type, data}` 见 §8.3 补充说明）

**Prerequisite:** Phase 1（`docs/superpowers/plans/2026-12-17-live-realtime-phase1-ecom-live.md`）已执行，`ecom-live` 已发布 `live:events:*`、签证票据、提供内部写接口。

## Global Constraints

- 模块：`ecom/live-realtime`，artifact `ecom-live-realtime`，包根 `com.cognora.ecom.live.realtime`，`spring.application.name: ecom-live-realtime`，端口 **8310**。
- **不得**引入 `platform-common-web` / `platform-common-core`（均带 `spring-boot-starter-web`/Servlet，会与 WebFlux 冲突）；**不得**引入 Dubbo、MyBatis、PostgreSQL、Flyway。只用本模块自己的常量/签名实现。
- 帧统一为 `{"type":"<帧类型>","data":{...}}`：
  - 服务端帧类型：`ready`（`data: {roomId, online, serverTime, instanceId, sampleEvery}`，`online` 为本节点该房间连接数，`sampleEvery` 为当前采样 N，1=不采样）、`message`（`data` 即 `LiveMessageView` 的 JSON：`id, roomId, userId, nickname, content, type, productId, createdAt`）、`viewer-count`（`{online, peak}`）、`like`（`{total}`）、`room-status`（`{status, startedAt, endedAt}`）、`product-pin`（`{linkId, productId, pinned}`）、`pong`（`{serverTime}`）、`error`（`{code, message, clientMsgId?}`）。
  - 客户端帧：`chat`（`data: {content, clientMsgId}`）、`ping`（`data: {clientTime?}`）。
- Redis key 必须与 Phase 1 `com.cognora.ecom.live.realtime.LiveRedisKeys` 完全一致：`live:ws:ticket:{ticket}`、`live:events:{tenant}:{room}`、`live:presence:{tenant}:{room}`、`live:presence:beat:{tenant}:{room}:{node}`。
- 关闭码：`4401` 票据无效/过期/已使用；`4403` Origin/房间不匹配/不允许；`4404` 房间结束；`4429` 频率/连接数/帧过大；`1013` 服务端过载/慢客户端；`1000` 空闲超时关闭（60s 无帧）。
- 握手失败：`/ws` 缺 `ticket`/`roomId` 参数或 `Origin` 不允许时，在 HTTP Upgrade 之前由 `WebFilter` 返回 `401`/`403`；票据在进入 `WebSocketHandler` 第一步用 `GETDEL` 消费，失败即 `session.close(4401/4403)`（符合 spec §8.2「已升级的连接用关闭码」）。
- 上行转发 HMAC 必须与 `platform/common/web` 的 `InternalSignatureCanonicalizer` 一致：
  `signingContent = timestamp + nonce + appId + uri + canonicalQuery`（POST 无 query，`canonicalQuery=""`），
  `signature = lowercase hex(HMAC-SHA256(secret, signingContent))`；`uri` 是 ecom-live 收到的
  `request.getRequestURI()`（`/api/v1/live/rooms/{roomId}/messages/internal`，不含网关前缀）。
  密钥候选顺序与 `InternalSignatureSecretResolver` 一致：`security.signature.app-secrets.internal-service` →
  `API_SECRET_INTERNAL_SERVICE` → `security.feign.secret-key` → `API_SECRET_INTERNAL_SECRET`，全空启动失败。
- 单元测试只用 Mockito / Reactor `StepVerifier` / `SimpleMeterRegistry`，**不启动 Spring 上下文**。HTTP/Redis/WS 生命周期集成测试在 Phase 3 用脚本冒烟。
- Maven 命令统一用：
  `& "C:\Users\Deng\.m2\wrapper\dists\apache-maven-3.9.16\0daed3be3ebd1c706f0e69e8b07c6b73f5cc4ea3dfce72a8d0ec2e849ca2ddb0\bin\mvn.cmd"`
- 每个 Task 结束 `git add` 并提交（`feat(live-realtime): ...` / `test(live-realtime): ...` / `chore(deploy): ...`）。

## Review Focus

- 慢客户端：某连接 outbox 满时只关闭该连接（`1013`）并累加 `live.realtime.slow_client`，**不能**阻塞同房间其它连接，也不能让 Redis 订阅线程抛异常。
- `472` 房间结束：收到 `ROOM_STATUS(status=ENDED)` 先尽力发 `room-status` 帧再以 `4404` 关闭全部连接并退订；晚到的连接（票据签发后在房间结束前未消费）无法再取票但 `consume` 后仍应按事件关闭——realroom 端只依赖事件。
- 单次票据：`GETDEL` 原子消费；过期/JSON 坏/房间不匹配/重复消费都拒绝并计 `live.realtime.ticket.rejected`；票据不存 audience。
- 采样：仅当房间本节点连接数 > `sampling.threshold` 且消息 `type == "CHAT"` 时按 `1/everyN` 采样；`GIFT`/`SYSTEM`/`PRODUCT`、`viewer-count`/`like`/`room-status`/`product-pin` 全量。
- 连接上限：每用户每房间 ≤3、每用户全站 ≤10（本节点，按 `tenantId+userId` 隔离租户）；超限以 `4429` 关闭且不注册。
- 事务/错误：网关自身不写 DB；Redis 不可用时票据 fail-closed（拒绝新连接），已有连接靠 Redis 自动重连继续；同步 fanout 路径捕获全部异常。

---

### Task 1: 模块脚手架、配置与指标

**Files:**
- Modify: `ecom/pom.xml`（`<module>live-realtime</module>`）
- Create: `ecom/live-realtime/pom.xml`
- Create: `ecom/live-realtime/Dockerfile`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/LiveRealtimeApplication.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeProperties.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeMetrics.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeRedisConfig.java`
- Create: `ecom/live-realtime/src/main/resources/application.yml`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/config/RealtimePropertiesTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/config/RealtimeMetricsTest.java`

**Interfaces:**
- Produces:
  - `pom.xml`：parent `com.cognora:ecom:2.2.0`（`../pom.xml`），artifactId `ecom-live-realtime`，deps：
    `spring-boot-starter-webflux`、`spring-boot-starter-data-redis-reactive`、`spring-boot-starter-actuator`、
    `spring-cloud-starter-alibaba-nacos-discovery`、`spring-cloud-starter-loadbalancer`、
    `lombok`（provided）、`spring-boot-starter-test`（test）、`io.projectreactor:reactor-test`（test）；
    build 插件 `spring-boot-maven-plugin` 配 `<skip>false</skip>`。
  - `LiveRealtimeApplication`：`@SpringBootApplication @EnableScheduling`，包 `com.cognora.ecom.live.realtime`。
  - `RealtimeProperties`（`@Data @Component @ConfigurationProperties(prefix = "cognora.live.realtime")`）：
    ```java
    private boolean enabled = true;
    private String instanceId = "";               // 空 → 启动时生成 UUID
    private String ecomLiveBaseUrl = "http://ecom-live";
    private List<String> allowedOrigins = new ArrayList<>(List.of(
            "http://localhost:3000", "http://127.0.0.1:3000"));
    private Chat chat = new Chat();
    private Connection connection = new Connection();
    private Presence presence = new Presence();
    private Sampling sampling = new Sampling();

    @Data public static class Chat {
        private long minIntervalMs = 2000;
        private int maxPerMinute = 20;
    }
    @Data public static class Connection {
        private int maxPerUserPerRoom = 3;
        private int maxPerUser = 10;
        private int maxFrameBytes = 8192;
        private int idleTimeoutSeconds = 60;
        private int outboundQueueSize = 256;
    }
    @Data public static class Presence {
        private long reportIntervalMs = 5000;
        private int beatTtlSeconds = 15;
        private int presenceTtlSeconds = 3600;
    }
    @Data public static class Sampling {
        private int threshold = 10000;
        private int everyN = 10;
    }
    ```
  - `RealtimeMetrics`（`@Component`，构造注入 `MeterRegistry`）：
    - `void connectionOpened(String roomKey)` / `void connectionClosed(String roomKey)`（`ConcurrentHashMap<String, AtomicInteger>`；Gauge `live.realtime.connections` 汇总全部房间，测试用 `SimpleMeterRegistry` 断言增减）
    - `void roomSubscribed()` / `void roomUnsubscribed()`（Gauge `live.realtime.rooms`）
    - `void recordFanout(Duration d)`（Timer `live.realtime.fanout.latency`，`publishPercentileHistogram()`）
    - `void slowClient()`（Counter `live.realtime.slow_client`）
    - `void upstreamFailure()`（Counter `live.realtime.upstream.failures`）
    - `void ticketRejected()`（Counter `live.realtime.ticket.rejected`）
    - `void sampled()`（Counter `live.realtime.sampled`）
  - `RealtimeRedisConfig`：
    - `@Bean ReactiveRedisMessageListenerContainer reactiveRedisMessageListenerContainer(ReactiveRedisConnectionFactory factory)`
    - `@Bean("presenceReportScript") DefaultRedisScript<Long>`：从 `classpath:lua/live/presence_report.lua` 加载（UTF-8），资源缺失/空抛 `IllegalStateException`（fail fast），`setResultType(Long.class)`。
  - `application.yml`：`server.port: 8310`；`spring.application.name: ecom-live-realtime`；Nacos discovery（`${NACOS_SERVER:localhost:8848}` / `${NACOS_NAMESPACE:}` / `DEFAULT_GROUP`）；`spring.data.redis` 与 `ecom/live` 一致（`${REDIS_HOST:localhost}`、`${REDIS_PORT:6379}`、`${REDIS_PASSWORD:}`、`database: 0`）；actuator 暴露 `health,info,metrics,prometheus`；顶层 `cognora.live.realtime` 默认值（`allowed-origins: ${LIVE_ALLOWED_ORIGINS:http://localhost:3000,http://127.0.0.1:3000}`、`ecom-live-base-url: ${ECOM_LIVE_BASE_URL:http://ecom-live}`、`presence.report-interval-ms: 5000` 等，与属性默认值一致）；**不要**出现 `spring.datasource`。

- [ ] **Step 1: 写失败测试**

`RealtimePropertiesTest`：
```java
@Test void defaultsMatchTheDesign() {
    RealtimeProperties p = new RealtimeProperties();
    assertEquals(2000, p.getChat().getMinIntervalMs());
    assertEquals(20, p.getChat().getMaxPerMinute());
    assertEquals(3, p.getConnection().getMaxPerUserPerRoom());
    assertEquals(10, p.getConnection().getMaxPerUser());
    assertEquals(8192, p.getConnection().getMaxFrameBytes());
    assertEquals(60, p.getConnection().getIdleTimeoutSeconds());
    assertEquals(256, p.getConnection().getOutboundQueueSize());
    assertEquals(10000, p.getSampling().getThreshold());
    assertEquals(10, p.getSampling().getEveryN());
    assertEquals(15, p.getPresence().getBeatTtlSeconds());
    assertEquals("http://ecom-live", p.getEcomLiveBaseUrl());
}
```
`RealtimeMetricsTest`（`new SimpleMeterRegistry()`）：
```java
@Test void gaugesAndCountersTrackConnectionsSlowClientsAndSampling() {
    RealtimeMetrics m = new RealtimeMetrics(registry);
    m.connectionOpened("t:1"); m.connectionOpened("t:1"); m.connectionClosed("t:1");
    assertEquals(1.0, registry.get("live.realtime.connections").gauge().value());
    m.roomSubscribed(); m.roomSubscribed(); m.roomUnsubscribed();
    assertEquals(1.0, registry.get("live.realtime.rooms").gauge().value());
    m.ticketRejected(); m.slowClient(); m.upstreamFailure(); m.sampled();
    assertEquals(1.0, registry.get("live.realtime.ticket.rejected").counter().count());
    assertEquals(1.0, registry.get("live.realtime.slow_client").counter().count());
    assertEquals(1.0, registry.get("live.realtime.upstream.failures").counter().count());
    assertEquals(1.0, registry.get("live.realtime.sampled").counter().count());
    m.recordFanout(Duration.ofMillis(5));
    assertEquals(1L, registry.get("live.realtime.fanout.latency").timer().count());
}
```

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="RealtimePropertiesTest,RealtimeMetricsTest" -f com.scm.parent/pom.xml`
Expected: 模块不存在/编译失败。

- [ ] **Step 3: 实现**

创建上述模块/配置/指标/`application.yml`/`Dockerfile`（内容参考 `ecom/live/Dockerfile`，`EXPOSE 8310`）。`RealtimeMetrics` 的 `Gauge` 用一个 `ConcurrentHashMap<String, AtomicInteger>` 并在 `connectionOpened/Closed` 里 `computeIfAbsent`；`register` 只注册一次（构造函数）。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="RealtimePropertiesTest,RealtimeMetricsTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/pom.xml ecom/live-realtime
git commit -m "feat(live-realtime): scaffold webflux realtime gateway module"
```

---

### Task 2: 共享常量、帧编解码与纯内存状态对象

**Files:**
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/redis/LiveRedisKeys.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/domain/RoomKey.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/domain/WsTicket.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/domain/ConnectionOutbox.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/domain/LiveConnection.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/chat/ChatRateLimiter.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/protocol/FrameCodec.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/protocol/ClientFrame.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/protocol/FrameCodecTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/chat/ChatRateLimiterTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/domain/ConnectionOutboxTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/domain/LiveConnectionTest.java`

**Interfaces:**
- `LiveRedisKeys`（final class，静态方法）：
  `wsTicket(String ticket)` → `live:ws:ticket:{ticket}`；
  `eventsChannel(String tenant, Long room)` → `live:events:{tenant}:{room}`；
  `presence(String tenant, Long room)` → `live:presence:{tenant}:{room}`；
  `presenceBeat(String tenant, Long room, String node)` → `live:presence:beat:{tenant}:{room}:{node}`；
  `presenceBeatPrefix(String tenant, Long room)` → `live:presence:beat:{tenant}:{room}:`。
- `RoomKey`：`record RoomKey(String tenantId, Long roomId)`，`String key()` → `tenantId + ":" + roomId`。
- `WsTicket`：`record WsTicket(String tenantId, String userId, Long roomId, long exp)`（Jackson 反序列化；字段名与 Phase 1 `WsTicketPayload` 一致）。
- `ConnectionOutbox`：
  ```java
  public class ConnectionOutbox {
      private final Sinks.Many<String> sink;
      public ConnectionOutbox(int capacity) {
          this.sink = Sinks.many().unicast().onBackpressureBuffer(new ArrayBlockingQueue<>(capacity));
      }
      /** @return false when the bounded queue cannot accept the frame (slow client). */
      public boolean offer(String frame) { return sink.tryEmitNext(frame) == Sinks.EmitResult.OK; }
      public Flux<String> flux() { return sink.asFlux(); }
      public void complete() { sink.tryEmitComplete(); }
  }
  ```
  若实现后发现 `Sinks` 在无订阅者时不按 `capacity` 报 `FAIL_OVERFLOW`（以测试为准），改为显式 `AtomicInteger queued` 计数守卫：`queued.incrementAndGet() > capacity` 时递减并返回 `false`，下游消费时递减（`Flux` 侧 `doOnNext`）。测试锁定语义：
  ```java
  ConnectionOutbox outbox = new ConnectionOutbox(2);
  assertTrue(outbox.offer("a"));
  assertTrue(outbox.offer("b"));
  assertFalse(outbox.offer("c"));
  ```
- `LiveConnection`：字段 `id`（UUID 字符串）、`tenantId`、`userId`、`roomId`、`WebSocketSession session`、`ConnectionOutbox outbox`、`ChatRateLimiter chatLimiter`，`AtomicBoolean closed`。方法：
  `RoomKey roomKey()`、`boolean offer(String frame)`（closed 时 false）、`Mono<Void> close(CloseStatus status)`（CAS closed 后 `session.close(status)`，已关闭返回 `Mono.empty()`）、`boolean closeNow(CloseStatus status)`（同步 CAS 后 `session.close(status).subscribe(ignored -> {}, err -> {})`，供 fanout 线程用）、`void markClosed()`、`boolean isClosed()`、getters。
- `ChatRateLimiter`（每连接一个，线程安全 `synchronized`）：构造 `(long minIntervalMs, int maxPerMinute)`；`boolean tryAcquire(long nowMillis)`：先剔除 `<= now - 60_000` 的时间戳；若队列最后一条距 `now` < `minIntervalMs` 返回 false；若队列 size >= `maxPerMinute` 返回 false；否则加入 `now` 返回 true。
- `ClientFrame`：`record ClientFrame(String type, String content, String clientMsgId, String clientTime)`。
- `FrameCodec`（`@Component`，构造注入 `ObjectMapper`）：
  - `String frame(String type, Object data)` → `{"type": type, "data": data}`（`ObjectMapper` 序列化 `Map.of("type", type, "data", data)`）。
  - `String frameNode(String type, JsonNode data)`（直接拼 `ObjectNode`，不二次序列化 payload）。
  - `String error(String code, String message, String clientMsgId)` → `frame("error", map code/message/clientMsgId)`（`clientMsgId` 为 null 时不放或放 null 均可，前端按可选处理）。
  - `Optional<ClientFrame> parseClient(String text)`：解析 `root.path("type")` 与 `root.path("data")`（`chat` 取 `content`、`clientMsgId`；`ping` 取 `clientTime`）；JSON 非法或缺 `type` 返回 `Optional.empty()`；未知 `type` 仍返回 `ClientFrame` 交由上层忽略。

- [ ] **Step 1: 写失败测试**

`FrameCodecTest`：
```java
private final FrameCodec codec = new FrameCodec(JsonMapper.builder().addModule(new JavaTimeModule()).build());

@Test void encodesServerFrameInEnvelope() throws Exception {
    ObjectNode data = codec.mapper? // 用 new ObjectMapper() 构造 JsonNode 或直接传 Map
    String json = codec.frame("viewer-count", Map.of("online", 10, "peak", 20));
    JsonNode node = new ObjectMapper().readTree(json);
    assertEquals("viewer-count", node.get("type").asText());
    assertEquals(10, node.get("data").get("online").asInt());
}
@Test void encodesMessageEventPayloadVerbatim() throws Exception {
    JsonNode payload = new ObjectMapper().readTree("{\"id\":\"123\",\"type\":\"GIFT\",\"content\":\"x\"}");
    JsonNode node = new ObjectMapper().readTree(codec.frameNode("message", payload));
    assertEquals("message", node.get("type").asText());
    assertEquals("123", node.get("data").get("id").asText());
    assertEquals("GIFT", node.get("data").get("type").asText());
}
@Test void parsesChatAndPingFrames() {
    ClientFrame chat = codec.parseClient("{\"type\":\"chat\",\"data\":{\"content\":\"hi\",\"clientMsgId\":\"m1\"}}").orElseThrow();
    assertEquals("chat", chat.type()); assertEquals("hi", chat.content()); assertEquals("m1", chat.clientMsgId());
    ClientFrame ping = codec.parseClient("{\"type\":\"ping\",\"data\":{}}").orElseThrow();
    assertEquals("ping", ping.type());
    assertTrue(codec.parseClient("not json").isEmpty());
    assertTrue(codec.parseClient("{\"data\":{}}").isEmpty());
}
@Test void encodesErrorFrameWithOptionalClientMsgId() throws Exception {
    JsonNode node = new ObjectMapper().readTree(codec.error("RATE_LIMITED", "slow down", "m1"));
    assertEquals("error", node.get("type").asText());
    assertEquals("RATE_LIMITED", node.get("data").get("code").asText());
    assertEquals("m1", node.get("data").get("clientMsgId").asText());
}
```
`ChatRateLimiterTest`：
```java
@Test void enforcesMinIntervalAndPerMinuteWindow() {
    ChatRateLimiter limiter = new ChatRateLimiter(2000, 20);
    assertTrue(limiter.tryAcquire(1_000));
    assertFalse(limiter.tryAcquire(2_000));   // 距上次 1s < 2s
    assertTrue(limiter.tryAcquire(3_000));    // 距上次 2s 允许
    // 同毫秒/间隔窗口内快速打满 20 条（每 2s 一条，用逐步推进的时钟），第 21 条在 60s 窗口内被拒
    long now = 3_000;
    int accepted = 2;
    while (accepted < 20) { now += 2_000; if (limiter.tryAcquire(now)) accepted++; }
    assertEquals(20, accepted);
    assertFalse(limiter.tryAcquire(now + 2_000)); // 60s 窗口内第 21 条
    assertTrue(limiter.tryAcquire(now + 60_001 + 2_000)); // 窗口滑出
}
```
（按 2s 间隔 20 条需要 40s，第 21 条在 42s 仍在窗口内；`now+60_001+2_000` 时旧记录已过期。）
`ConnectionOutboxTest` 与 `LiveConnectionTest`：
```java
@Test void closeIsIdempotentAndOnlyClosesOnce() {
    WebSocketSession session = mock(WebSocketSession.class);
    when(session.close(any())).thenReturn(Mono.empty());
    LiveConnection c = new LiveConnection("id1", "t1", "u1", 9L, session, new ConnectionOutbox(4), new ChatRateLimiter(2000, 20));
    StepVerifier.create(c.close(new CloseStatus(4401, "bad"))).verifyComplete();
    StepVerifier.create(c.close(new CloseStatus(4401, "bad"))).verifyComplete();
    verify(session, times(1)).close(any());
    assertTrue(c.isClosed());
    assertFalse(c.offer("x"));
}
```
- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="FrameCodecTest,ChatRateLimiterTest,ConnectionOutboxTest,LiveConnectionTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现上述类（注意 `LiveRedisKeys` 全部 key 与 Phase 1 对齐；`ConnectionOutbox`/`LiveConnection` 按测试语义实现）。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="FrameCodecTest,ChatRateLimiterTest,ConnectionOutboxTest,LiveConnectionTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/java ecom/live-realtime/src/test/java
git commit -m "feat(live-realtime): add protocol codec, connection primitives and rate limiter"
```

---

### Task 3: 票据消费、Origin 策略与握手过滤器

**Files:**
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/security/TicketException.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/security/OriginPolicy.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/security/WsTicketService.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/web/LiveHandshakeWebFilter.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/security/WsTicketServiceTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/security/OriginPolicyTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/web/LiveHandshakeWebFilterTest.java`

**Interfaces:**
- `TicketException`（`RuntimeException`）：字段 `int closeCode`、`String errorCode`；构造 `(int closeCode, String errorCode, String message)`；getters `getCloseCode()`、`getErrorCode()`。
- `OriginPolicy`（`@Component`，构造 `RealtimeProperties`）：`boolean isAllowed(String origin)`：`allowedOrigins` 为空 → `true`；包含 `"*"` → `true`；`origin` 为空/空白 → `true`（非浏览器客户端/健康检查）；否则 `allowedOrigins.contains(origin.trim())`（精确匹配 scheme://host[:port]）。
- `WsTicketService`（`@Component`，构造 `(ReactiveStringRedisTemplate redis, ObjectMapper objectMapper, RealtimeMetrics metrics)`）：`Mono<WsTicket> consume(String ticket, Long roomId)`：
  - `ticket` 空或 `roomId` null → `Mono.error(new TicketException(4401, "TICKET_INVALID", "Missing ticket or roomId"))` 并 `metrics.ticketRejected()`（只计一次）。
  - `redis.opsForValue().getAndDelete(LiveRedisKeys.wsTicket(ticket))` → `switchIfEmpty(Mono.error(ticket invalid))` → parse JSON into `WsTicket`（失败 → 4401）；`exp <= System.currentTimeMillis()` → 4401；`!roomId.equals(payload.roomId())` → `new TicketException(4403, "ROOM_MISMATCH", "Ticket not for this room")`；所有失败路径调用一次 `metrics.ticketRejected()`（用 `doOnError` 或分支里调）。Redis 异常（`DataAccessException`）转成 `TicketException(1013, "TICKET_UNAVAILABLE", ...)` 并记 `ticketRejected`（fail-closed）。
  - 成功返回 payload。
- `LiveHandshakeWebFilter`（`@Component @Order(Ordered.HIGHEST_PRECEDENCE + 1)`，实现 `WebFilter`，构造 `(OriginPolicy originPolicy)`）：
  - 仅处理 `GET` 且 path 精确为 `/ws`；其它路径/方法直接 `chain.filter(exchange)`。
  - 读取 query `ticket`、`roomId`；`ticket` 空白或 `roomId` 非数字 → `response.setStatusCode(HttpStatus.UNAUTHORIZED)` + `setComplete()`。
  - `Origin` 头存在且 `!originPolicy.isAllowed(origin)` → `HttpStatus.FORBIDDEN` + `setComplete()`。
  - 否则放行。

- [ ] **Step 1: 写失败测试**

`WsTicketServiceTest`（`mock(ReactiveStringRedisTemplate.class)` + `mock(ReactiveValueOperations.class)`）：
```java
@BeforeEach void setUp() {
    when(redis.opsForValue()).thenReturn(valueOps);
    service = new WsTicketService(redis, new ObjectMapper(), metrics);
    validJson = "{\"tenantId\":\"t1\",\"userId\":\"u1\",\"roomId\":9,\"exp\":" + (System.currentTimeMillis() + 30_000) + "}";
}
@Test void consumesTicketOnceAndReturnsPayload() {
    when(valueOps.getAndDelete("live:ws:ticket:abc")).thenReturn(Mono.just(validJson));
    WsTicket t = service.consume("abc", 9L).block();
    assertEquals(new WsTicket("t1", "u1", 9L, ...), t); // 断言 tenantId/userId/roomId
}
@Test void rejectsMissingTicket() {
    StepVerifier.create(service.consume("", 9L)).expectErrorSatisfies(e ->
        assertEquals(4401, ((TicketException) e).getCloseCode())).verify();
    assertEquals(1.0, registry.counter("live.realtime.ticket.rejected").count());
}
@Test void rejectsReusedOrUnknownTicket() {
    when(valueOps.getAndDelete("live:ws:ticket:abc")).thenReturn(Mono.empty());
    StepVerifier.create(service.consume("abc", 9L)).expectErrorSatisfies(e -> assertEquals(4401, ((TicketException) e).getCloseCode())).verify();
}
@Test void rejectsExpiredTicket() { /* exp = now - 1 → 4401 */ }
@Test void rejectsRoomMismatchWith4403() { /* payload.roomId=9, param=8 → 4403 */ }
@Test void rejectsMalformedJsonWith4401() { /* "bad" → 4401 */ }
@Test void redisFailureRejectsFailClosed() {
    when(valueOps.getAndDelete(anyString())).thenReturn(Mono.error(new RedisConnectionFailureException("down")));
    StepVerifier.create(service.consume("abc", 9L)).expectErrorSatisfies(e -> assertTrue(((TicketException) e).getCloseCode() == 1013)).verify();
}
```
`OriginPolicyTest`：默认配置允许 `http://localhost:3000`、`http://127.0.0.1:3000`、拒绝 `https://evil.example`、允许空 Origin；`allowedOrigins=["*"]` 允许任意；显式配置只允许列出的 origin。
`LiveHandshakeWebFilterTest`（`MockServerWebExchange.from(MockServerHttpRequest.get("/ws?ticket=a&roomId=1"))`，用 `AtomicBoolean chainCalled` 的 stub chain）：
- 缺 `ticket` → 401，chain 未调用；
- `roomId=abc` → 401；
- `Origin: https://evil.example` → 403，chain 未调用；
- 合法请求 → chain 被调用；
- 非 `/ws` 路径原样放行（不校验参数）。

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="WsTicketServiceTest,OriginPolicyTest,LiveHandshakeWebFilterTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现；注意 `WsTicketService.consume` 可以用 `Mono.defer` 包住并把所有错误路径统一 `doOnError(e -> metrics.ticketRejected())`（避免 Redis 错误的 `TicketException` 计数两次：用 `onErrorMap` 先转成 `TicketException`，`doOnError` 在转换之后计一次）。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="WsTicketServiceTest,OriginPolicyTest,LiveHandshakeWebFilterTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/security ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/web ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/security ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/web
git commit -m "feat(live-realtime): consume one-time ws tickets and validate handshake origin"
```

---

### Task 4: 连接注册表（上限、房间计数、关闭房间）

**Files:**
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/connection/RegisterOutcome.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/connection/ConnectionRegistry.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/connection/ConnectionRegistryTest.java`

**Interfaces:**
- `enum RegisterOutcome { REGISTERED, USER_ROOM_LIMIT_EXCEEDED, USER_TOTAL_LIMIT_EXCEEDED }`
- `ConnectionRegistry`（`@Component`，构造 `(RealtimeProperties properties, RealtimeMetrics metrics)`）：
  - `synchronized RegisterOutcome register(LiveConnection conn)`：
    - `identityKey = tenantId + ":" + userId`；`roomKey`；
    - 当前 `identityKey` 在该房间连接数 >= `maxPerUserPerRoom` → `USER_ROOM_LIMIT_EXCEEDED`；
    - 当前 `identityKey` 全站连接数 >= `maxPerUser` → `USER_TOTAL_LIMIT_EXCEEDED`；
    - 否则加入 `Map<RoomKey, Set<LiveConnection>> rooms` 与 `Map<String, Set<LiveConnection>> byUser`，`metrics.connectionOpened(roomKey.key())`，返回 `REGISTERED`。
  - `synchronized void unregister(LiveConnection conn)`：从两个 map 移除（空集合删除），只有确实移除过才 `metrics.connectionClosed(roomKey.key())`（幂等）。
  - `synchronized int roomCount(String tenantId, Long roomId)`；`synchronized int roomCount(RoomKey room)`；`synchronized int totalConnections()`；
  - `synchronized Map<RoomKey, Integer> roomCounts()`（快照，只含 >0 的房间）；
  - `synchronized List<LiveConnection> connectionsOf(RoomKey room)`（快照 `List.copyOf`，供 fanout 迭代时不持锁）；
  - `void closeRoom(RoomKey room, CloseStatus status)`：对快照内每个连接调用 `closeNow(status)`（不在这里 unregister，连接的 receive/send `doFinally` 会清理；测试只需断言每个 `session.close(status)` 被调用）。
- [ ] **Step 1: 写失败测试**

```java
// helper: LiveConnection conn(String tenant, String user, long room) with mock WebSocketSession
@Test void enforcesPerUserPerRoomAndGlobalLimits() {
    RealtimeProperties props = new RealtimeProperties();
    ConnectionRegistry registry = new ConnectionRegistry(props, new RealtimeMetrics(new SimpleMeterRegistry()));
    // 同 user 同 room 最多 3
    assertEquals(REGISTERED, registry.register(conn("t","u1",1)));
    assertEquals(REGISTERED, registry.register(conn("t","u1",1)));
    assertEquals(REGISTERED, registry.register(conn("t","u1",1)));
    assertEquals(USER_ROOM_LIMIT_EXCEEDED, registry.register(conn("t","u1",1)));
    // 同 user 跨房间总数最多 10（已 3）
    for (long r = 2; r <= 4; r++) { registry.register(conn("t","u1",r)); registry.register(conn("t","u1",r)); registry.register(conn("t","u1",r)); } // 3+9=12? 见实现：超过 10 时被拒
    assertEquals(10, registry.totalConnections()); // register 返回值在循环中忽略但总数封顶 10
    // 不同租户隔离
    assertEquals(REGISTERED, registry.register(conn("t2","u1",1)));
}
@Test void unregisterFreesSlotsAndUpdatesCounts() { /* register 1 → roomCount=1 → unregister → roomCount=0, total=0, roomCounts 不含空房间；重复 unregister 不重复减 gauge */ }
@Test void closeRoomClosesEveryConnectionWithGivenStatus() { /* 2 conns in room; registry.closeRoom(room, new CloseStatus(4404,"ROOM_ENDED")); verify 两个 session.close(eq(status)) */ }
```
（循环部分按真实逻辑写断言：每次 `register` 返回 `REGISTERED` 直到 total=10，第 11 个返回 `USER_TOTAL_LIMIT_EXCEEDED`。）

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest=ConnectionRegistryTest -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现，注意 `synchronized` 保护所有 map 读写，`metrics` 计数只在成功注册/实际移除时调用。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest=ConnectionRegistryTest -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/connection ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/connection
git commit -m "feat(live-realtime): track local connections with per-user and per-room limits"
```

---

### Task 5: Fan-out 扇出、大房间采样、慢客户端关闭与房间结束

**Files:**
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/fanout/FanoutService.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/subscription/RoomSubscriptionRegistry.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/fanout/FanoutServiceTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/subscription/RoomSubscriptionRegistryTest.java`

**Interfaces:**
- `FanoutService`（`@Component @Slf4j`，构造 `(ObjectMapper objectMapper, FrameCodec frameCodec, ConnectionRegistry connections, RealtimeProperties properties, RealtimeMetrics metrics)`）：
  - `public void onEvent(String tenantId, Long roomId, String eventJson)`：
    - 计时 `long start = System.nanoTime()`，`finally` 里 `metrics.recordFanout(Duration.ofNanos(System.nanoTime() - start))`；所有异常捕获 `log.warn("Live event fanout failed: tenant={}, room={}", tenantId, roomId, ex)`。
    - 解析 `root = objectMapper.readTree(eventJson)`；`eventType = root.path("type").asText("")`；`payload = root.path("payload")`；未知 `eventType` 直接返回。
    - 映射：`MESSAGE→"message"`、`VIEWER_COUNT→"viewer-count"`、`LIKE→"like"`、`ROOM_STATUS→"room-status"`、`PRODUCT_PIN→"product-pin"`。
    - 采样：仅当 `eventType=="MESSAGE"` 且 `payload.path("type").asText()` 等于 `"CHAT"`（`GIFT`/`SYSTEM`/`PRODUCT` 永不采样）且 `connections.roomCount(tenantId, roomId) > properties.getSampling().getThreshold()` 时：`long seq = messageSeq.computeIfAbsent(roomKey, k -> new AtomicLong()).incrementAndGet()`；`everyN = Math.max(1, properties.getSampling().getEveryN())`；`seq % everyN != 0` → `metrics.sampled()` 并 return（本轮不下发）。
    - 组帧：`frame = frameCodec.frameNode(frameType, payload)`；遍历 `connections.connectionsOf(roomKey)`：`if (!conn.offer(frame)) { metrics.slowClient(); conn.closeNow(new CloseStatus(1013, "SLOW_CLIENT")); }`。
    - `ROOM_STATUS` 且 `"ENDED".equals(payload.path("status").asText())`：在尽力 `offer` 之后调用 `connections.closeRoom(roomKey, new CloseStatus(4404, "ROOM_ENDED"))`。
    - 提供 `int sampleEveryFor(String tenantId, Long roomId)`：连接数 > threshold 时返回 `Math.max(1, everyN)` 否则 `1`（供 `ready` 帧使用）。
- `RoomSubscriptionRegistry`（`@Component @Slf4j`，构造 `(ReactiveRedisMessageListenerContainer container, FanoutService fanout, ConnectionRegistry connections, RealtimeMetrics metrics)`）：
  - `Map<RoomKey, Disposable> subscriptions = new ConcurrentHashMap<>()`；
  - `public void ensureSubscribed(RoomKey room)`：`subscriptions.computeIfAbsent(room, key -> { metrics.roomSubscribed(); return container.receive(ChannelTopic.of(LiveRedisKeys.eventsChannel(key.tenantId(), key.roomId()))) .map(RedisMessage::getBody) .retryWhen(Retry.backoff(Long.MAX_VALUE, Duration.ofSeconds(1)).maxBackoff(Duration.ofSeconds(30))) .subscribe(body -> fanout.onEvent(key.tenantId(), key.roomId(), body), err -> log.warn("Room subscription failed: {}", key.key(), err)); });`
  - `public void releaseIfEmpty(RoomKey room)`：`if (connections.roomCount(room) > 0) return; Disposable d = subscriptions.remove(room); if (d != null) { d.dispose(); metrics.roomUnsubscribed(); }`
  - `public int subscribedRoomCount()`（测试/观测用）。

- [ ] **Step 1: 写失败测试**

`FanoutServiceTest`：构造 `RealtimeProperties` 可调阈值/采样；`ConnectionRegistry` 真实对象 + mock `WebSocketSession` 的 `LiveConnection`；`FrameCodec(new ObjectMapper())`；`SimpleMeterRegistry`。
```java
@Test void broadcastsMessageFrameToEveryConnectionInRoom() {
    conn("u1"); conn("u2");
    String event = "{\"eventId\":\"e1\",\"type\":\"MESSAGE\",\"tenantId\":\"t\",\"roomId\":1," +
        "\"occurredAt\":\"2026-01-01T00:00:00Z\",\"payload\":{\"id\":\"123\",\"roomId\":\"1\",\"type\":\"CHAT\",\"content\":\"hi\"}}";
    fanout.onEvent("t", 1L, event);
    // 断言两个连接的 outbox.flux() StepVerifier 首帧包含 "\"type\":\"message\"" 与 "\"content\":\"hi\""
}
@Test void samplesOnlyChatAboveThresholdAndNeverGifts() {
    props.getSampling().setThreshold(2); props.getSampling().setEveryN(10);
    for (int i = 0; i < 3; i++) conn("u" + i); // 3 > 2
    // 发 10 条 CHAT 事件：恰好 1 条到达（第 10 条），9 条被采样；counter live.realtime.sampled == 9
    // 发 1 条 GIFT 事件：一定到达，不采样
    // 发 1 条 VIEWER_COUNT 事件：一定到达
}
@Test void closesSlowClientWithoutAffectingOthers() {
    LiveConnection slow = conn("u1"); LiveConnection fast = conn("u2");
    // 填满 slow.outbox（capacity 由 ConnectionOutbox 构造；LiveConnection 用 capacity=1 构造）
    assertFalse(slow.outbox().offer("filler")); // 或再塞一帧让后续 offer 失败
    // 触发 onEvent：slow.offer 失败 → session.close(CloseStatus(1013,...)) 被调用，slow 计入 slow_client；fast 仍收到帧
}
@Test void endedRoomStatusIsBroadcastThenAllConnectionsClosedWith4404() {
    conn("u1"); conn("u2");
    fanout.onEvent("t", 1L, "{\"type\":\"ROOM_STATUS\",\"payload\":{\"status\":\"ENDED\"}}");
    // 断言 outbox 首帧 type=room-status；verify session.close(argThat(c -> c.getCode() == 4404)) 各一次
}
```
`RoomSubscriptionRegistryTest`：
```java
@Test void subscribesOncePerRoomAndReleasesWhenLastConnectionLeaves() {
    ReactiveRedisMessageListenerContainer container = mock(...);
    when(container.receive(any(ChannelTopic.class))).thenReturn(Flux.never());
    // 注册 1 个 conn，roomCount > 0
    registry.ensureSubscribed(room); registry.ensureSubscribed(room);
    verify(container, times(1)).receive(ChannelTopic.of("live:events:t:1"));
    // 仍有连接时 releaseIfEmpty 不退订
    registry.releaseIfEmpty(room); assertEquals(1, registry.subscribedRoomCount());
    // 移除唯一连接后 releaseIfEmpty 退订
    connections.unregister(conn); registry.releaseIfEmpty(room);
    assertEquals(0, registry.subscribedRoomCount());
    // 再次 ensureSubscribed 会重新订阅
    registry.ensureSubscribed(room);
    verify(container, times(2)).receive(any(ChannelTopic.class));
}
```
（`RoomSubscriptionRegistry` 的 `ensureSubscribed` 里 `Flux.never()` 用 `subscribe` 返回的 `Disposable` 可 `dispose()`。）

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="FanoutServiceTest,RoomSubscriptionRegistryTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现。注意 `FanoutService` 的 `messageSeq` 用 `ConcurrentHashMap<RoomKey, AtomicLong>`；房间结束不需要清理该计数器（房间重开时可保留或按需；无影响）。`RoomSubscriptionRegistry` 的 `container.receive(...)` 工厂：`ReactiveRedisMessageListenerContainer.receive(ChannelTopic...)` 返回 `Flux<RedisMessage>`；`RedisMessage.getBody()` 是 `ByteBuffer`（Reactive 版本！）——注意把 `ByteBuffer` 解码成 UTF-8 字符串：`StandardCharsets.UTF_8.decode(msg.getBody()).toString()`，不是在 `map` 里直接当 String。测试用 `RedisMessage` 时按实际 API mock，确保 StreamUtils/ByteBuffer 处理正确。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="FanoutServiceTest,RoomSubscriptionRegistryTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/fanout ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/subscription ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/fanout ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/subscription
git commit -m "feat(live-realtime): fan out room events with sampling and slow-client backpressure"
```

---

### Task 6: 上行转发——HMAC 签名与 ecom-live 内部写接口

**Files:**
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/security/InternalSignatureSigner.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/security/SignatureHeaderFactory.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/upstream/UpstreamResult.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/upstream/UpstreamErrorMapper.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/upstream/UpstreamForwarder.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeSecurityConfig.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeWebClientConfig.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/security/SignatureHeaderFactoryTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/upstream/UpstreamForwarderTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/upstream/UpstreamErrorMapperTest.java`

**Interfaces:**
- `InternalSignatureSigner`（final class）：
  - `public static String signingContent(String timestamp, String nonce, String appId, String uri, String canonicalQuery)` → 原样拼接。
  - `public static String hmacHex(String secretKey, String signingContent)`：`Mac.getInstance("HmacSHA256")`，`SecretKeySpec(secretKey.getBytes(UTF_8), "HmacSHA256")`，输出小写 hex（`HexFormat.of().formatHex(bytes)`）。
- `SignatureHeaderFactory`：
  - `public static SignatureHeaderFactory fromEnvironment(Environment env)`：按候选顺序取第一个非空白 secret（`security.signature.app-secrets.internal-service`、`API_SECRET_INTERNAL_SERVICE`、`security.feign.secret-key`、`API_SECRET_INTERNAL_SECRET`），全空抛 `IllegalStateException`；appId 候选 `security.feign.app-id`、`API_APP_ID`，默认 `"internal-service"`。
  - 测试构造：`public SignatureHeaderFactory(String secret, String appId, Clock clock, Supplier<String> nonceSupplier)`。
  - `public Map<String, String> headers(String uri)`：`ts = String.valueOf(clock.millis())`、`nonce = nonceSupplier.get()`，返回不可变 map：`X-Timestamp`、`X-Nonce`、`X-App-Id`、`X-Signature`（`InternalSignatureSigner.hmacHex(secret, signingContent(ts, nonce, appId, uri, ""))`）。
  - `public Map<String, String> headers(String uri, long timestampMillis, String nonce)`（测试/重试复用 nonce 用）。
- `RealtimeSecurityConfig`：`@Bean SignatureHeaderFactory signatureHeaderFactory(Environment env) { return SignatureHeaderFactory.fromEnvironment(env); }`。
- `RealtimeWebClientConfig`：
  ```java
  @Bean @LoadBalanced
  WebClient.Builder loadBalancedWebClientBuilder() { return WebClient.builder(); }
  @Bean
  WebClient ecomLiveWebClient(@LoadBalanced WebClient.Builder builder, RealtimeProperties properties) {
      return builder.clone().baseUrl(properties.getEcomLiveBaseUrl()).build();
  }
  ```
  （如 `@LoadBalanced` 注入 Builder 的类型解析有问题，改为 `@Bean @LoadBalanced WebClient ecomLiveWebClient(RealtimeProperties properties)` 并 `WebClient.builder().baseUrl(...).build()`，注入点按 bean 名称 `ecomLiveWebClient` 区分；以本地启动冒烟为准。）
- `UpstreamResult`：`record UpstreamResult(boolean ok, String errorCode, String errorMessage)`，静态 `ok()` → `(true, null, null)`，`failure(code, msg)`。
- `UpstreamErrorMapper`（static 工具类）：`static UpstreamResult map(int httpStatus, String body)`：
  - 解析 `body` 为 JSON（容错失败继续按状态码）：若 `node.has("id")`（成功返回 `LiveMessageView`）→ `UpstreamResult.ok()`；
  - 若 JSON 有 `code` 且 `code == 200` 且非错误信封 → `ok()`；
  - `message = node.path("message").asText("")`；`bodyCode = node.path("code").asInt(0)`；
  - `message.contains("MESSAGE_BLOCKED")` → `failure("MESSAGE_BLOCKED", "消息包含敏感词")`；
  - `httpStatus == 429 || bodyCode == 429` → `failure("RATE_LIMITED", "发送太频繁，请稍后再试")`；
  - `httpStatus == 409 || bodyCode == 409 || message.contains("ROOM_NOT_LIVE") || message.contains("Room is not live")` → `failure("ROOM_NOT_LIVE", "直播间已结束")`；
  - `httpStatus == 400 || bodyCode == 400 || message.contains("Invalid argument") || message.contains("content")` → `failure("MESSAGE_INVALID", "消息内容不合法")`；
  - 其它 → `failure("UPSTREAM_ERROR", "消息发送失败")`。
- `UpstreamForwarder`（`@Component @Slf4j`，构造 `(WebClient ecomLiveWebClient, SignatureHeaderFactory signatureHeaderFactory, RealtimeMetrics metrics)`）：
  - `public Mono<UpstreamResult> forwardChat(WsTicket ticket, String content, String clientMsgId)`：
    - `uri = "/api/v1/live/rooms/" + ticket.roomId() + "/messages/internal"`；
    - `sig = signatureHeaderFactory.headers(uri)`；
    - body map：`userId = ticket.userId()`、`content`、`clientMsgId`（昵称不传，ecom-live 默认 `"观众"`）；
    - `webClient.post().uri(uri).header("X-Tenant-Id", ticket.tenantId()).headers(h -> sig.forEach(h::set)).contentType(ApplicationMediaType.APPLICATION_JSON).bodyValue(body).exchangeToMono(resp -> resp.bodyToMono(String.class).defaultIfEmpty("").map(b -> UpstreamErrorMapper.map(resp.statusCode().value(), b)))`
    - `.onErrorResume(ex -> { metrics.upstreamFailure(); log.warn("Upstream chat forward failed: roomId={}", ticket.roomId(), ex); return Mono.just(UpstreamResult.failure("UPSTREAM_UNAVAILABLE", "服务暂时不可用，请稍后重试")); })`。
    - 注意：不得记录 `content` 到日志。

- [ ] **Step 1: 写失败测试**

`SignatureHeaderFactoryTest`：
```java
@Test void producesPlatformCompatibleHmacHeaders() {
    SignatureHeaderFactory f = new SignatureHeaderFactory("secret", "internal-service",
            Clock.fixed(Instant.ofEpochMilli(1700000000000L), ZoneOffset.UTC), () -> "n1");
    Map<String, String> headers = f.headers("/api/v1/live/rooms/1/messages/internal");
    assertEquals("1700000000000", headers.get("X-Timestamp"));
    assertEquals("n1", headers.get("X-Nonce"));
    assertEquals("internal-service", headers.get("X-App-Id"));
    // 与 platform InternalSignatureCanonicalizer 相同的固定向量（已用 Python hmac 校验）：
    assertEquals("c37e488a9a86bb24ac54429b50edc7d33ce5d33eaf59d2b5ff2ffb96cd888a12", headers.get("X-Signature"));
}
@Test void resolvesSecretUsingPlatformCandidateOrder() {
    MockEnvironment env = new MockEnvironment().withProperty("API_SECRET_INTERNAL_SERVICE", "from-env");
    assertNotNull(SignatureHeaderFactory.fromEnvironment(env));
    assertThrows(IllegalStateException.class, () -> SignatureHeaderFactory.fromEnvironment(new MockEnvironment()));
    MockEnvironment preferred = new MockEnvironment()
            .withProperty("security.signature.app-secrets.internal-service", "platform")
            .withProperty("API_SECRET_INTERNAL_SERVICE", "from-env");
    // 断言优先取 platform：可用 headers(...) 输出与 secret=platform 的固定值比对，或暴露 getter；实现时提供 package-private secret() 供测试断言
}
```
`UpstreamErrorMapperTest`：覆盖成功（2xx 带 `id`）、2xx 但错误信封 `{"code":400,"message":"Invalid argument"}` → `MESSAGE_INVALID`、400 `"Business error: MESSAGE_BLOCKED"` → `MESSAGE_BLOCKED`、409 `"ROOM_NOT_LIVE"` → `ROOM_NOT_LIVE`、429 → `RATE_LIMITED`、500 → `UPSTREAM_ERROR`。
`UpstreamForwarderTest`（用 `WebClient.builder().exchangeFunction(req -> { captured = req; return Mono.just(ClientResponse.create(HttpStatus.OK).header(CONTENT_TYPE,"application/json").body("{\"id\":\"1\"}").build()); }).build()`）：
```java
@Test void postsSignedInternalRequestWithTenantHeader() {
    UpstreamForwarder forwarder = new UpstreamForwarder(webClient, factory, metrics);
    WsTicket ticket = new WsTicket("tenant-1", "user-1", 9L, 123L);
    UpstreamResult r = forwarder.forwardChat(ticket, "hello", "m1").block();
    assertTrue(r.ok());
    assertEquals("http://ecom-live/api/v1/live/rooms/9/messages/internal", captured.url().toString());
    assertEquals("tenant-1", captured.headers().getFirst("X-Tenant-Id"));
    assertEquals("n1", captured.headers().getFirst("X-Nonce"));
    assertEquals(factory.headers("/api/v1/live/rooms/9/messages/internal", ts, "n1").get("X-Signature"), captured.headers().getFirst("X-Signature"));
    // 读取 body（DataBufferUtils.join(captured.body()).block()）断言包含 userId/hello/clientMsgId
}
@Test void mapsUpstreamErrorStatusToResult() { /* 429 响应 → !ok && errorCode=RATE_LIMITED */ }
@Test void networkFailureMapsToUpstreamUnavailableAndCountsMetric() { /* exchangeFunction 返回 Mono.error(new IOException("down")) → UPSTREAM_UNAVAILABLE + live.realtime.upstream.failures == 1 */ }
```
（签名断言用固定 `Clock`/`nonceSupplier` 构造的 `SignatureHeaderFactory`，避免随机 nonce 竞态。）

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="SignatureHeaderFactoryTest,UpstreamErrorMapperTest,UpstreamForwarderTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现。**不要**把 `content` 写进日志。WebClient body decode 注意 `ClientRequest` 已被发送后 body 读取方式；测试可用 Mockito mock `ExchangeFunction` 或在 `ExchangeFunction` 内复制 body 字符串后再构建响应，避免请求体被释放导致测试读不到。实现时若不便于读 body，可只断言 header/url（body 由 ecom-live 集成冒烟覆盖）。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="SignatureHeaderFactoryTest,UpstreamErrorMapperTest,UpstreamForwarderTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/java ecom/live-realtime/src/test/java
git commit -m "feat(live-realtime): sign and forward chat frames to ecom-live internal endpoint"
```

---

### Task 7: 上行帧处理与 WebSocket 会话处理器

**Files:**
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/web/InboundFrameProcessor.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/web/LiveWebSocketHandler.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeWebConfig.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/web/InboundFrameProcessorTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/web/LiveWebSocketHandlerTest.java`

**Interfaces:**
- `InboundFrameProcessor`（`@Component`，构造 `(FrameCodec codec, UpstreamForwarder forwarder, RealtimeProperties properties, RealtimeMetrics metrics, Clock clock)`；Clock 用 `@Bean Clock systemClock()`，配置类里提供）：
  - `public Mono<Void> process(LiveConnection conn, WsTicket ticket, String text)`：
    - 若 `text.getBytes(UTF_8).length > properties.getConnection().getMaxFrameBytes()` → `conn.closeNow(new CloseStatus(4429, "FRAME_TOO_LARGE"))` 返回 `Mono.empty()`；
    - `codec.parseClient(text)` 为空 → `Mono.empty()`；
    - `ping` → `conn.offer(codec.frame("pong", Map.of("serverTime", Instant.now(clock).toString())))`，返回 `Mono.empty()`；
    - `chat`：`if (!conn.chatLimiter().tryAcquire(clock.millis())) { conn.offer(codec.error("RATE_LIMITED", "发送太频繁，请稍后再试", frame.clientMsgId())); return Mono.empty(); }`；否则 `forwarder.forwardChat(ticket, frame.content(), frame.clientMsgId()).doOnNext(result -> { if (!result.ok()) conn.offer(codec.error(result.errorCode(), result.errorMessage(), frame.clientMsgId())); }).then()`；
    - 其它 `type` 忽略。
- `LiveWebSocketHandler`（`@Component @Slf4j`，实现 `WebSocketHandler`，构造 `(WsTicketService ticketService, ConnectionRegistry connections, RoomSubscriptionRegistry subscriptions, PresenceReporter presenceReporter, InboundFrameProcessor inbound, FrameCodec codec, RealtimeProperties properties)`）：
  - `public Mono<Void> handle(WebSocketSession session)`：
    1. 从 `session.getHandshakeInfo().getUri()` 解析 query `roomId`（Long）与 `ticket`（用 `UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("roomId")` / `"ticket"`；解析失败直接 `session.close(new CloseStatus(4401, "TICKET_INVALID"))`）。
    2. `ticketService.consume(ticket, roomId)`；失败 `onErrorResume(TicketException.class, ex -> session.close(new CloseStatus(ex.getCloseCode(), ex.getErrorCode())))`（不订阅、不注册）。
    3. 成功：构造 `LiveConnection`（`id=UUID.randomUUID().toString()`、`ConnectionOutbox(properties.connection.outboundQueueSize)`、`new ChatRateLimiter(properties.chat.minIntervalMs, properties.chat.maxPerMinute)`）；`connections.register(conn)`；非 `REGISTERED` → `session.close(new CloseStatus(4429, "CONNECTION_LIMIT"))`。
    4. 注册成功后：`subscriptions.ensureSubscribed(conn.roomKey())`；发送 `ready` 帧到 outbox：`codec.frame("ready", Map.of("roomId", String.valueOf(roomId), "online", connections.roomCount(conn.roomKey()), "serverTime", Instant.now().toString(), "instanceId", nodeId, "sampleEvery", sampleEveryFor))`（`nodeId` 从 `PresenceReporter.nodeId()` 获取；`sampleEvery` 由 `FanoutService.sampleEveryFor` 计算，注入 `FanoutService` 或复制计算——优先注入 `FanoutService` 调用 `sampleEveryFor`）。
    5. 组合收发：
       ```java
       Mono<Void> send = session.send(conn.outbox().flux().map(session::textMessage));
       Mono<Void> receive = session.receive()
               .map(WebSocketMessage::getPayloadAsText)
               .timeout(Duration.ofSeconds(properties.getConnection().getIdleTimeoutSeconds()))
               .concatMap(text -> inbound.process(conn, ticket, text))
               .onErrorResume(TimeoutException.class, ex -> { log.debug("Idle timeout: {}", roomKey); return session.close(new CloseStatus(1000, "IDLE_TIMEOUT")); })
               .then()
               .doFinally(signal -> { conn.outbox().complete(); cleanup(conn); });
       return Mono.when(send, receive);
       ```
       注意 `session.close` 可能重复调用：`LiveConnection.close` CAS 保证只关一次；`receive` 超时路径用 `conn.close(...)` 而不是直接 `session.close`；`cleanup(conn)`：`connections.unregister(conn)`、`subscriptions.releaseIfEmpty(conn.roomKey())`、若该房间计数为 0 则 `presenceReporter.removeNode(conn.roomKey())`（fire-and-forget `subscribe()`），并 `conn.markClosed()`。`cleanup` 必须幂等（用 `AtomicBoolean cleaned` 或依赖 unregister 幂等）。
- `RealtimeWebConfig`：
  - `@Bean public HandlerMapping liveWebSocketHandlerMapping(LiveWebSocketHandler handler)`：`SimpleUrlHandlerMapping`，`urlMap = Map.of("/ws", handler)`，`order = -1`。
  - `@Bean public Clock realtimeClock() { return Clock.systemUTC(); }`
  - 不要重复声明 `WebSocketHandlerAdapter`（Boot WebFlux 自动配置已注册；如启动冒烟发现 WS 升级 415/404，再显式补一个并确认无冲突）。

- [ ] **Step 1: 写失败测试**

`InboundFrameProcessorTest`（mock `UpstreamForwarder`、`FrameCodec` 用真实 `new FrameCodec(new ObjectMapper())`、`RealtimeMetrics` 用 `SimpleMeterRegistry`、`Clock.fixed`；`LiveConnection` 可用 mock `WebSocketSession` + 真实 `ConnectionOutbox`/`ChatRateLimiter`）：
```java
@Test void repliesPongToPing() {
    processor.process(conn, ticket, "{\"type\":\"ping\",\"data\":{}}").block();
    // 断言 outbox.flux() 第一帧 type=pong 且 data.serverTime 存在
}
@Test void rateLimitsSecondChatWithinMinInterval() {
    // forwarder.forwardChat 返回 Mono.just(ok)
    processor.process(conn, ticket, "{\"type\":\"chat\",\"data\":{\"content\":\"a\",\"clientMsgId\":\"m1\"}}").block();
    processor.process(conn, ticket, "{\"type\":\"chat\",\"data\":{\"content\":\"b\",\"clientMsgId\":\"m2\"}}").block();
    verify(forwarder, times(1)).forwardChat(any(), any(), any());
    // 第二帧得到 error 帧 code=RATE_LIMITED clientMsgId=m2
}
@Test void forwardsChatAndTurnsUpstreamErrorIntoErrorFrame() {
    when(forwarder.forwardChat(any(), eq("bad"), eq("m1")))
        .thenReturn(Mono.just(UpstreamResult.failure("MESSAGE_BLOCKED", "消息包含敏感词")));
    processor.process(conn, ticket, "{\"type\":\"chat\",\"data\":{\"content\":\"bad\",\"clientMsgId\":\"m1\"}}").block();
    // outbox 首帧 type=error data.code=MESSAGE_BLOCKED clientMsgId=m1
}
@Test void oversizedFrameClosesWith4429() {
    // 9000 字节文本 → session.close(argThat(s -> s.getCode() == 4429))；forwarder 未调用
}
```
`LiveWebSocketHandlerTest`（mock `WebSocketSession` / `HandshakeInfo`；`when(session.getHandshakeInfo()).thenReturn(new HandshakeInfo(URI.create("ws://x/ws?ticket=abc&roomId=9"), new HttpHeaders(), Mono.empty(), null))`——按实际构造器参数写；`when(session.close(any())).thenReturn(Mono.empty())`）：
- 票据失败（`ticketService.consume` 返回 `Mono.error(new TicketException(4401, "TICKET_INVALID", "bad"))`）→ `session.close` 收到 code 4401；`connections.register` 未被调用；
- 连接上限：`ticketService.consume` 成功但 `connections` 已被 3 个同 user 连接占满 → `session.close` code 4429；
- 有效连接：`session.send(any())` stub 返回 `Mono.never()`，`session.receive()` 返回 `Flux.never()` → 验证 `subscriptions.ensureSubscribed(room)` 调用且 `session.send` 的参数首帧为 `ready` JSON（用 `StepVerifier` 订阅捕获的 `Publisher<WebSocketMessage>`；`WebSocketMessage` 可用 mock 或真实 text message，按实际 API 构造）。

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="InboundFrameProcessorTest,LiveWebSocketHandlerTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现 `InboundFrameProcessor` 与 `LiveWebSocketHandler`（`LiveWebSocketHandler` 需要注入 `FanoutService` 以获取 `sampleEveryFor`）。注意 `session.receive()` 在客户端断开时完成/报错，`cleanup` 要保证在 `doFinally` 执行一次（`send` 和 `receive` 的任一终止都触发，取决于 `Mono.when` 的取消传播；用 `Mono.when(send, receive).doFinally(sig -> { conn.outbox().complete(); cleanup(conn); })` 更稳妥）。`cleanup` 内部 `presenceReporter.removeNode` 仅当 `connections.roomCount(roomKey) == 0` 时调用。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="InboundFrameProcessorTest,LiveWebSocketHandlerTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/web ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/config/RealtimeWebConfig.java ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/web
git commit -m "feat(live-realtime): handle websocket sessions with ready frame, chat forwarding and cleanup"
```

---

### Task 8: Presence 上报与 Lua 脚本

**Files:**
- Create: `ecom/live-realtime/src/main/resources/lua/live/presence_report.lua`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/presence/PresenceReporter.java`
- Create: `ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/presence/PresenceReportScheduler.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/presence/PresenceReporterTest.java`
- Test: `ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/presence/PresenceReportSchedulerTest.java`

**Interfaces:**
- `presence_report.lua`：
  ```lua
  -- KEYS[1] = live:presence:{tenant}:{room} (ZSET member=nodeId score=count)
  -- KEYS[2] = this node's beat key live:presence:beat:{tenant}:{room}:{nodeId}
  -- ARGV[1] = nodeId
  -- ARGV[2] = connectionCount (0 removes this node)
  -- ARGV[3] = presence TTL seconds (3600)
  -- ARGV[4] = beat TTL seconds (15)
  -- ARGV[5] = beat key prefix live:presence:beat:{tenant}:{room}:
  local count = tonumber(ARGV[2])
  if count > 0 then
    local nodes = redis.call('ZRANGE', KEYS[1], 0, -1)
    for _, node in ipairs(nodes) do
      if node ~= ARGV[1] and redis.call('EXISTS', ARGV[5] .. node) == 0 then
        redis.call('ZREM', KEYS[1], node)
      end
    end
    redis.call('ZADD', KEYS[1], count, ARGV[1])
    redis.call('EXPIRE', KEYS[1], ARGV[3])
    redis.call('SET', KEYS[2], '1', 'EX', ARGV[4])
  else
    redis.call('ZREM', KEYS[1], ARGV[1])
    redis.call('DEL', KEYS[2])
  end
  local entries = redis.call('ZRANGE', KEYS[1], 0, -1, 'WITHSCORES')
  local total = 0
  for i = 2, #entries, 2 do
    total = total + tonumber(entries[i])
  end
  return total
  ```
- `PresenceReporter`（`@Component @Slf4j`，构造 `(ReactiveStringRedisTemplate redis, @Qualifier("presenceReportScript") RedisScript<Long> script, ConnectionRegistry connections, RealtimeProperties properties, RealtimeMetrics metrics)`）：
  - `public String nodeId()`：`properties.getInstanceId()` 非空则用之，否则构造时生成一次 `UUID.randomUUID().toString()` 缓存。
  - `public Mono<Long> reportRoom(RoomKey room, int count)`：`keys = List.of(LiveRedisKeys.presence(t, r), LiveRedisKeys.presenceBeat(t, r, nodeId()))`；`args = List.of(nodeId(), String.valueOf(count), String.valueOf(properties.getPresence().getPresenceTtlSeconds()), String.valueOf(properties.getPresence().getBeatTtlSeconds()), LiveRedisKeys.presenceBeatPrefix(t, r))`；`redis.execute(script, keys, args).next().defaultIfEmpty(0L)`；`onErrorResume(DataAccessException.class, ex -> { log.warn("Presence report failed: {}", room.key(), ex); return Mono.just(0L); })`（也可捕获 RuntimeException 防止事件循环出错）。
  - `public Mono<Void> reportAll()`：`registry.roomCounts()` 快照 → `Flux.fromIterable(entries).concatMap(e -> reportRoom(e.getKey(), e.getValue()).then()).then()`（每个房间错误已内部吞掉）。
  - `public void removeNode(RoomKey room)`：`reportRoom(room, 0).subscribe(ignored -> {}, ex -> log.warn(...))`。
- `PresenceReportScheduler`（`@Component @RequiredArgsConstructor @Slf4j`，字段 `PresenceReporter reporter`）：
  - `@Scheduled(fixedDelayString = "${cognora.live.realtime.presence.report-interval-ms:5000}") public void report() { reporter.reportAll().subscribe(ignored -> {}, ex -> log.warn("Presence scheduled report failed", ex)); }`
- [ ] **Step 1: 写失败测试**

`PresenceReporterTest`（mock `ReactiveStringRedisTemplate`；`when(redis.execute(any(RedisScript.class), anyList(), anyList())).thenReturn(Flux.just(12L))`；`ConnectionRegistry` 真实对象注册 2 个 conn 到 `t:1`；`RealtimeProperties` 设置 `instanceId="node-A"`）：
```java
@Test void reportsAllActiveRoomsWithNodeCountAndBeatTtl() {
    reporter.reportAll().block();
    verify(redis).execute(eq(script), eq(List.of("live:presence:t:1", "live:presence:beat:t:1:node-A")),
        eq(List.of("node-A", "2", "3600", "15", "live:presence:beat:t:1:")));
}
@Test void generateNodeIdWhenNotConfigured() { /* instanceId 空 → nodeId 非空且多次调用相同 */ }
@Test void removeNodeReportsZero() {
    reporter.removeNode(new RoomKey("t", 1L));
    verify(redis).execute(eq(script), anyList(), eq(List.of("node-A", "0", "3600", "15", "live:presence:beat:t:1:")));
}
@Test void redisFailureIsSwallowed() {
    when(redis.execute(any(RedisScript.class), anyList(), anyList())).thenReturn(Flux.error(new RedisConnectionFailureException("down")));
    StepVerifier.create(reporter.reportRoom(new RoomKey("t", 1L), 2)).expectNext(0L).verifyComplete();
}
```
`PresenceReportSchedulerTest`：mock `PresenceReporter`，`when(reporter.reportAll()).thenReturn(Mono.empty())`，调用 `new PresenceReportScheduler(reporter).report()`，verify `reportAll()` 被调用。
（`ReactiveStringRedisTemplate.execute` 的具体重载以实际编译为准；若只有 `execute(script, keys, args...)` 则测试改用对应的 matcher。）

- [ ] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="PresenceReporterTest,PresenceReportSchedulerTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [ ] **Step 3: 实现**

按 Interfaces 实现。`RealtimeRedisConfig`（Task 1）已注册 `presenceReportScript`，确保 Lua 资源在 `src/main/resources/lua/live/presence_report.lua`。

- [ ] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live-realtime -Dtest="PresenceReporterTest,PresenceReportSchedulerTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 5: Commit**

```powershell
git add ecom/live-realtime/src/main/resources/lua ecom/live-realtime/src/main/java/com/cognora/ecom/live/realtime/presence ecom/live-realtime/src/test/java/com/cognora/ecom/live/realtime/presence
git commit -m "feat(live-realtime): report node presence and beat to redis"
```

---

### Task 9: 网关路由与安全、受众路径、部署与 CI 产物

**Files:**
- Modify: `platform/gateway/src/main/resources/application.yaml`
- Modify: `platform/gateway/src/main/java/com/cognora/platform/gateway/config/GatewaySecurityConfig.java`
- Modify: `platform/gateway/src/test/java/com/cognora/platform/gateway/config/GatewayRouteConfigTest.java`
- Modify: `platform/gateway/src/test/java/com/cognora/platform/gateway/config/GatewaySecurityConfigTest.java`
- Create: `platform/gateway/src/test/java/com/cognora/platform/gateway/config/GatewayRealtimeConfigTest.java`
- Modify: `docker-compose.yml`
- Modify: `scripts/gen_ecom_k8s_manifests.py`
- Create (generated): `deploy/k8s/ecom-live-realtime.yaml`
- Modify: `.github/workflows/maven-build.yml`
- Modify: `AGENTS.md`（Ports 表加 `Live Realtime | 8310`）

**Interfaces:**
- `platform/gateway/src/main/resources/application.yaml`：
  - `spring.cloud.gateway.server.webflux.routes` 在 `platform-agent` 路由后追加（注意缩进与现有路由同级）：
    ```yaml
    - id: ecom-live-realtime-ws
      uri: lb:ws://ecom-live-realtime
      predicates:
        - Path=/ecom-live-realtime/**
      filters:
        - StripPrefix=1
      order: -1
    ```
  - `security.signature.whitelist` 追加 `- /ecom-live-realtime/**`（注释：WebSocket 升级由一次性票据鉴权，浏览器无法计算平台 HMAC）。
  - `security.audience.mall-allowed-paths` 追加（买家直播端点）：
    ```yaml
    - /ecom-live/api/v1/live/rooms/*/detail
    - /ecom-live/api/v1/live/rooms/*/ws-ticket
    - /ecom-live/api/v1/live/rooms/*/messages
    - /ecom-live/api/v1/live/rooms/*/view
    - /ecom-live/api/v1/live/rooms/*/like
    - /ecom-live/api/v1/live/rooms/*/reviews
    - /ecom-live/api/v1/live/rooms/*/reviews/*
    - /ecom-live/api/v1/live/rooms/*/tips
    - /ecom-live/api/v1/live/rooms/*/tips/rank
    - /ecom-live/api/v1/live/tips/*
    - /ecom-live/api/v1/live/live-products/*/click
    - /ecom-live/api/v1/live/gift-catalog
    ```
- `GatewaySecurityConfig.springSecurityFilterChain` 的 `permitAll()` 列表追加 `"/ecom-live-realtime/ws"`（只放行 WS 入口；`/ecom-live-realtime/**` 其它路径仍走 `audienceAuthorizationManager`）。
- `docker-compose.yml` 在 `ecom-live` 块后追加：
  ```yaml
  ecom-live-realtime:
    profiles: ["ecommerce"]
    build:
      context: ./ecom/live-realtime
    container_name: ecom-live-realtime
    environment:
      REDIS_HOST: redis
      NACOS_SERVER: nacos:8848
      API_SECRET_INTERNAL_SERVICE: ${API_SECRET_INTERNAL_SERVICE:?API_SECRET_INTERNAL_SERVICE must be set in .env}
      LIVE_ALLOWED_ORIGINS: ${LIVE_ALLOWED_ORIGINS:-http://localhost:3000,http://127.0.0.1:3000,http://192.168.0.121:3000}
      ECOM_LIVE_BASE_URL: http://ecom-live
    ports:
      - "8310:8310"
    depends_on:
      - redis
      - nacos
    networks:
      - scm-network
  ```
- `scripts/gen_ecom_k8s_manifests.py` 的 `SERVICES` 追加 `Service("live-realtime", "ecom-live-realtime", 8310, None, flat=True)`；运行 `python scripts/gen_ecom_k8s_manifests.py` 生成 `deploy/k8s/ecom-live-realtime.yaml`。
- `.github/workflows/maven-build.yml` 的 `docker-build.strategy.matrix.include` 追加：
  ```yaml
  - service: ecom-live-realtime
    path: ecom/live-realtime
  ```
- 测试：
  - `GatewayRealtimeConfigTest`（SnakeYAML 读 `application.yaml`，参照 `GatewayRouteConfigTest`）：
    - route `/ecom-live-realtime/**` 存在，`uri == "lb:ws://ecom-live-realtime"`，predicates 含 `Path=/ecom-live-realtime/**`，filters 含 `StripPrefix=1`，`order == -1`；
    - `security.signature.whitelist` 含 `/ecom-live-realtime/**`；
    - `security.audience.mall-allowed-paths` 包含上面 12 条买家路径。
  - `GatewayRouteConfigTest` 追加同 route 断言（或只由新测试覆盖，二选一，不要重复）。
  - `GatewaySecurityConfigTest.publicRoutesAndAliasesRemainPermittedWithoutCsrf` 参数化列表追加 `"/ecom-live-realtime/ws"`；新增 `realtimeNonWsPathStillRequiresAuthentication`（`/ecom-live-realtime/other` 无 Bearer → 401，decoder 未被调用）。
- [ ] **Step 1: 写失败测试**

先写 `GatewayRealtimeConfigTest` 与 `GatewaySecurityConfigTest` 的两处断言，运行确认失败。
Run: `& $mvn test -pl ../platform/gateway -Dtest="GatewayRealtimeConfigTest,GatewaySecurityConfigTest,GatewayRouteConfigTest" -f com.scm.parent/pom.xml`
Expected: `GatewayRealtimeConfigTest` 失败（路由/白名单未配置）、`GatewaySecurityConfigTest` 的 `/ecom-live-realtime/ws` 返回 401。

- [ ] **Step 2: 实现网关配置与安全改动**

按 Interfaces 修改 `application.yaml`（routes / whitelist / mall-allowed-paths）、`GatewaySecurityConfig.java`；注意 YAML 中 `platform-agent` 路由当前有两行重复的 `order: -1`（lines 60-61），不要顺手改动无关内容，只追加新路由。

- [ ] **Step 3: 运行网关测试确认通过**

Run: `& $mvn test -pl ../platform/gateway -Dtest="GatewayRealtimeConfigTest,GatewaySecurityConfigTest,GatewayRouteConfigTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [ ] **Step 4: 部署/CI 改动并校验脚本**

- 修改 `docker-compose.yml`、`scripts/gen_ecom_k8s_manifests.py`、`.github/workflows/maven-build.yml`、`AGENTS.md`；运行：
  `python scripts/gen_ecom_k8s_manifests.py`（生成 `deploy/k8s/ecom-live-realtime.yaml`）
  `python scripts/gen_ecom_k8s_manifests.py --check`（期望 `10 ecom manifests are up to date.`）
  `python scripts/ci/check_port_conflicts.py`（期望 `No port conflicts: ...`，8310 只出现一处）
- 注意 `check_port_conflicts.py` 会把 `ecom-live-realtime/application.yml` 的 8310 与 compose 的 `"8310:8310"` 视为同一服务（`_same_service` 按 `ecom-live-realtime` 名称匹配）；若脚本报冲突，核对 compose service 名必须是 `ecom-live-realtime`。

- [ ] **Step 5: Commit**

```powershell
git add platform/gateway/src/main/resources/application.yaml platform/gateway/src/main/java/com/cognora/platform/gateway/config/GatewaySecurityConfig.java platform/gateway/src/test/java/com/cognora/platform/gateway/config docker-compose.yml scripts/gen_ecom_k8s_manifests.py deploy/k8s/ecom-live-realtime.yaml .github/workflows/maven-build.yml AGENTS.md
git commit -m "feat(gateway): route and secure live realtime websocket, wire deployment manifests"
```

---

### Task 10: 模块全量校验

- [ ] **Step 1: 运行实时网关全部单测与网关测试**

Run:
```powershell
& $mvn test -pl ../ecom/live-realtime -f com.scm.parent/pom.xml
& $mvn test -pl ../platform/gateway -Dtest="GatewayRealtimeConfigTest,GatewaySecurityConfigTest,GatewayRouteConfigTest" -f com.scm.parent/pom.xml
```
Expected: BUILD SUCCESS。

- [ ] **Step 2: 静态脚本校验**

Run:
```powershell
python scripts/gen_ecom_k8s_manifests.py --check
python scripts/ci/check_port_conflicts.py
```
Expected: 全部通过。

- [ ] **Step 3: 提交**（若前序任务已各自提交，无额外改动则跳过；如有修复，`git commit -m "test(live-realtime): fix full module verification"`）

---

## 完成标准（Phase 2）

- `ecom/live-realtime` 单元测试全绿，模块可打包为可执行 jar（`spring-boot-maven-plugin` skip=false），端口 8310。
- 网关 `GatewayRealtimeConfigTest` / `GatewaySecurityConfigTest` / `GatewayRouteConfigTest` 全绿：`/ecom-live-realtime/**` 路由、`/ws` permitAll、HMAC 白名单、买家受众路径均已配置。
- `deploy/k8s/ecom-live-realtime.yaml` 由生成器产出且 `--check` 通过；`docker-compose.yml` 带 `ecom-live-realtime`；`check_port_conflicts.py` 通过；CI docker 矩阵增加 `ecom-live-realtime`。
- 与 Phase 1 的 key/协议/关闭码约定一致，可供 Phase 3 前端联调与压测。

## 后续计划

- Phase 3：`docs/superpowers/plans/2026-12-17-live-realtime-phase3-web.md` — `cognora-aura-web` 接入 `useLiveRoomSocket`、重连/补洞/降级、乐观 UI、Vitest/Playwright、联调冒烟与压测脚本/容量报告模板。
