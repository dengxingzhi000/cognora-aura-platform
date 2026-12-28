# 直播间实时互动 Phase 1：ecom-live 后端 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** 让 `ecom-live` 具备实时互动所需的全部服务端原语——一次性连接票据、Redis Pub/Sub 事件广播、弹幕治理（限流+敏感词）、点赞热 key 聚合、在线人数汇总与回写、打赏榜 SQL 聚合、内部弹幕写接口——同时保持现有轮询接口可用。

**Architecture:** 在 `ecom/live` 内新增 `realtime` 包承载事件模型、Redis 键与 Lua 脚本、限流/敏感词/在线/点赞/票据服务；事件经 `StringRedisTemplate` 发布到 `live:events:{tenant}:{room}`，由 Phase 2 的独立 `ecom-live-realtime` 服务订阅并扇出。数据库无迁移：在线数、峰值、点赞以 Redis 为准，定时任务批量回写 `live_room`。

**Tech Stack:** Java 21、Spring Boot 4.2.1、Spring Data Redis (`StringRedisTemplate` + Lua)、Jackson 3、Micrometer、MyBatis-Plus、JUnit 5 + Mockito（不启动 Spring 上下文）。

**Spec:** `docs/superpowers/specs/2026-12-16-live-realtime-design.md`（已批准，2026-12-17）

## Global Constraints

- 包根：`com.cognora.ecom.live`；配置前缀：`cognora.live`（`@ConfigurationProperties` 用 `cognora.*`，不要改）。
- **不新增数据库表/列/Flyway 迁移**；`live_room` 现有字段语义：`viewer_count`=当前在线，`peak_viewer_count`/`like_count` lifetime。
- 所有 Redis key 以 `live:` 开头并包含 `tenantId`；租户从 `TenantContextHolder.getRequiredTenantId().toString()` 取。
- 单元测试只用 Mockito / 纯对象，**不启动 Spring 上下文**（CI 约束，见 `docs/development/COVERAGE_GATE.md`）。测试中用 `TenantContextHolder.setTenantId(UUID)` 并在 `@AfterEach` 调 `TenantContextHolder.clear()`。
- 现有 5 个测试类必须保持绿色；修改构造函数后同步更新测试的 `setUp`。
- 现有轮询契约保留；返回 DTO 时**不得**暴露 `tenantId`。
- Redis 降级语义：限流 fail-open（记 `live.ratelimit.degraded`）、敏感词 fail-closed（始终生效）、在线数返回 0 且 `degraded=true`、点赞回退 DB `like_count + 1`、事件发布失败不抛给业务。
- 不在心跳/点赞/推送热路径上写 PostgreSQL（定时回写除外）。
- Maven 不在 PATH，命令统一用：
  `& "C:\Users\Deng\.m2\wrapper\dists\apache-maven-3.9.16\0daed3be3ebd1c706f0e69e8b07c6b73f5cc4ea3dfce72a8d0ec2e849ca2ddb0\bin\mvn.cmd"`
  首次构建前确认内部 BOM 已安装：`& $mvn install -DskipTests -f bom/pom.xml`。
- 每个 Task 结束都要 `git add` 并提交，提交信息用 `feat(live): ...` / `test(live): ...`。

## Review Focus

- Redis 不可用（连接异常 `DataAccessException`）时：发弹幕走 fail-open 继续落库、点赞回退 DB 自增、`view`/`snapshot` 返回 0 且 `degraded=true`——不能 500。
- 房间非 `LIVE`（`PENDING`/`ENDED`）时：`view` 返回 0 且不写 Redis；`like`/发弹幕/`ws-ticket` 返回明确冲突错误，不产生 presence/消息。
- 事务回滚时（`markPaid`/`startRoom`/`endRoom`/`pin` 抛异常）：不得发布对应事件（`publishAfterCommit` 只挂 `afterCommit`）。
- 点赞本地聚合 flush 失败时：待刷新增量必须加回，不能丢失；多实例/回写用 `GREATEST` 保证 `like_count` 只增。
- 弹幕内容：控制字符被剥除、首尾空白被 trim；敏感词大小写不敏感；恰好等于最大长度仍允许、超 1 个字符拒绝。

---

### Task 1: 实时事件基础（配置、指标、Redis 键、事件模型、广播器）

**Files:**
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/config/LiveProperties.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/LiveEventType.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/LiveEvent.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/event/ViewerCountPayload.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/event/LikePayload.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/event/RoomStatusPayload.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/event/ProductPinPayload.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/LiveRedisKeys.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/LiveMetrics.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/LiveEventBroadcaster.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/realtime/LiveEventBroadcasterTest.java`

**Interfaces:**
- Consumes: 无
- Produces:
  - `LiveProperties`（`@Data @Component @ConfigurationProperties(prefix = "cognora.live")`），嵌套类与默认值：
    `Moderation { List<String> blockedWords = new ArrayList<>(); int maxMessageLength = 500; }`、
    `Chat { long minIntervalMs = 2000; int maxPerMinute = 20; }`、
    `Like { int maxPerMinute = 30; long batchFlushIntervalMs = 200; long broadcastThrottleMs = 1000; }`、
    `Presence { long onlineBroadcastThrottleMs = 5000; int beatTtlSeconds = 15; int peakTtlSeconds = 86400; long flushLockMs = 5000; }`、
    `Ticket { int ttlSeconds = 60; }`；每个嵌套类为 `@Data` 静态类，getter 名如 `getModeration().getBlockedWords()`。
  - `enum LiveEventType { MESSAGE, VIEWER_COUNT, LIKE, ROOM_STATUS, PRODUCT_PIN }`
  - `record LiveEvent(String eventId, LiveEventType type, String tenantId, Long roomId, Instant occurredAt, Object payload)`
  - `record ViewerCountPayload(int online, int peak)`
  - `record LikePayload(long total)`
  - `record RoomStatusPayload(String status, LocalDateTime startedAt, LocalDateTime endedAt)`
  - `record ProductPinPayload(@JsonSerialize(using = ToStringSerializer.class) Long linkId, @JsonSerialize(using = ToStringSerializer.class) Long productId, boolean pinned)`
  - `LiveRedisKeys`（final class，全部 `public static String`）：
    `eventsChannel(String tenantId, Long roomId)` → `live:events:{t}:{r}`；
    `presence(t,r)` → `live:presence:{t}:{r}`；
    `presenceBeat(t,r,node)` → `live:presence:beat:{t}:{r}:{node}`；
    `online(t,r)` → `live:online:{t}:{r}`；
    `peak(t,r)` → `live:peak:{t}:{r}`；
    `likeTotal(t,r)` → `live:like:total:{t}:{r}`；
    `likeRate(t,r,user)` → `live:like:rate:{t}:{r}:{user}`；
    `chatRate(t,r,user)` → `live:chat:rate:{t}:{r}:{user}`；
    `chatLast(t,r,user)` → `live:chat:last:{t}:{r}:{user}`；
    `activeRooms()` → `live:active:rooms`；
    `likeDirty()` → `live:like:dirty`；
    `viewerBcast(t,r)` → `live:viewer:bcast:{t}:{r}`；
    `likeBcast(t,r)` → `live:like:bcast:{t}:{r}`；
    `wsTicket(String ticket)` → `live:ws:ticket:{ticket}`；
    `flushLock()` → `live:flush:lock`。
  - `LiveMetrics`（`@Component`，构造注入 `MeterRegistry`）：`void eventPublished(LiveEventType type)`（Counter `live.events.published` tag `type`）、`void eventPublishFailed()`（`live.events.publish.failures`）、`void rateLimitRejected(String type)`（`live.ratelimit.rejected` tag `type`）、`void moderationBlocked()`（`live.moderation.blocked`）、`void rateLimitDegraded()`（`live.ratelimit.degraded`）、`void presenceFlush(Duration duration)`（Timer `live.presence.flush`）、`void likeBatchFlush(Duration duration)`（Timer `live.like.hotkey.batch`）。
  - `LiveEventBroadcaster`（`@RequiredArgsConstructor @Slf4j @Component`，依赖 `StringRedisTemplate`、`ObjectMapper`、`LiveMetrics`）：
    - `public LiveEvent publish(LiveEventType type, Long roomId, Object payload)`
    - `public LiveEvent publishAfterCommit(LiveEventType type, Long roomId, Object payload)`
    - 行为：`tenantId = TenantContextHolder.getRequiredTenantId().toString()`；生成 `eventId = UUID.randomUUID().toString()`、`occurredAt = Instant.now()`；`redis.convertAndSend(LiveRedisKeys.eventsChannel(tenantId, roomId), objectMapper.writeValueAsString(event))`；任何异常只 `log.warn` + `metrics.eventPublishFailed()`，再返回事件对象。`publishAfterCommit` 在 `TransactionSynchronizationManager.isSynchronizationActive()` 为真时注册 `TransactionSynchronization.afterCommit()` 回调里调用发布，否则立即发布。**不需要单独的 `afterCompletion` 实现**（`afterCommit` 只在提交成功后调用）。

- [x] **Step 1: 写失败测试 `LiveEventBroadcasterTest`**

```java
@ExtendWith(MockitoExtension.class)
class LiveEventBroadcasterTest {
    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");
    @Mock private StringRedisTemplate redis;
    @Mock private MeterRegistry meterRegistry; // 用 SimpleMeterRegistry 更简单时可直接 new SimpleMeterRegistry()
    private final ObjectMapper objectMapper = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private LiveEventBroadcaster broadcaster;

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        broadcaster = new LiveEventBroadcaster(redis, objectMapper, new LiveMetrics(new SimpleMeterRegistry()));
    }
    @AfterEach void tearDown() { TenantContextHolder.clear(); }

    @Test void publishSendsEventJsonToTenantRoomChannel() {
        broadcaster.publish(LiveEventType.LIKE, 42L, new LikePayload(7));
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(eq("live:events:" + TENANT + ":42"), json.capture());
        assertTrue(json.getValue().contains("\"type\":\"LIKE\""));
        assertTrue(json.getValue().contains("\"tenantId\":\"" + TENANT + "\""));
        assertTrue(json.getValue().contains("\"payload\":{\"total\":7}"));
    }

    @Test void publishSwallowsRedisFailure() {
        when(redis.convertAndSend(anyString(), anyString())).thenThrow(new RedisConnectionFailureException("down"));
        assertDoesNotThrow(() -> broadcaster.publish(LiveEventType.LIKE, 42L, new LikePayload(1)));
    }

    @Test void publishAfterCommitWaitsForCommit() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, 1L,
                    new RoomStatusPayload("LIVE", LocalDateTime.now(), null));
            verify(redis, never()).convertAndSend(anyString(), anyString());
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            verify(redis).convertAndSend(eq("live:events:" + TENANT + ":1"), anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test void publishAfterCommitSkipsRolledBackTransaction() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, 1L,
                    new RoomStatusPayload("LIVE", LocalDateTime.now(), null));
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            verify(redis, never()).convertAndSend(anyString(), anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
```

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveEventBroadcasterTest -f com.scm.parent/pom.xml`
Expected: 编译失败（`LiveEventBroadcaster` 等类不存在），以及 `LiveProperties` 未定义。

- [x] **Step 3: 实现上述 Interfaces 中列出的全部类**

要点：`LiveEvent` 与 payload 用 Java record；`LiveMetrics` 构造 `Counter.builder(name).tag("type", type).register(registry)` 与 `Timer.builder("live.presence.flush").publishPercentileHistogram().register(registry)`（`record(Duration)`）；`LiveEventBroadcaster` 用 `objectMapper.writeValueAsString`，捕获 `Exception`（含 `JsonProcessingException`）后 `log.warn("Live event publish failed: type={}, roomId={}", type, roomId, ex)`。

- [x] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveEventBroadcasterTest -f com.scm.parent/pom.xml`
Expected: Tests run: 4, Failures: 0, Errors: 0。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/config/LiveProperties.java ecom/live/src/main/java/com/cognora/ecom/live/realtime ecom/live/src/test/java/com/cognora/ecom/live/realtime/LiveEventBroadcasterTest.java
git commit -m "feat(live): add realtime event model, redis keys and broadcaster"
```

---

### Task 2: 弹幕治理——敏感词与 Redis 限流

**Files:**
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveModerationService.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveModerationServiceImpl.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveRateLimiterService.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveRateLimiterServiceImpl.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/config/LiveRedisScriptsConfig.java`
- Create: `ecom/live/src/main/resources/lua/live/chat_rate_limit.lua`
- Create: `ecom/live/src/main/resources/lua/live/like_rate_limit.lua`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveModerationServiceImplTest.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveRateLimiterServiceImplTest.java`

**Interfaces:**
- Consumes: `LiveProperties`、`LiveMetrics`、`LiveRedisKeys`（Task 1）
- Produces:
  - `ILiveModerationService`：
    - `String sanitize(String content)`：剥除所有 `Character.isISOControl(c)` 字符并 `trim()`；`null` 返回 `""`。
    - `void validate(String content)`：空/纯空白 → `IllegalArgumentException("content is required")`；长度 > `moderation.maxMessageLength` → `IllegalArgumentException("content must not exceed 500 characters")`；包含任一配置敏感词（大小写不敏感、`content.toLowerCase(Locale.ROOT).contains(word.toLowerCase(Locale.ROOT))`，忽略空词条）→ `new BusinessException(400, HttpStatus.BAD_REQUEST, "MESSAGE_BLOCKED")` 且 `metrics.moderationBlocked()`。
  - `ILiveRateLimiterService`：
    - `enum ChatDecision { ALLOWED, TOO_FAST, RATE_LIMITED }`
    - `ChatDecision checkChat(Long roomId, String userId)`
    - `boolean checkLike(Long roomId, String userId)`
  - `LiveRedisScriptsConfig`：`@Bean("chatRateLimitScript") DefaultRedisScript<Long>`、`@Bean("likeRateLimitScript") DefaultRedisScript<Long>`，通过 `ClassPathResource("lua/live/xxx.lua").getContentAsString(StandardCharsets.UTF_8)` 加载，资源缺失时抛 `IllegalStateException`（fail fast）。
  - `chat_rate_limit.lua`（`KEYS[1]=chatLast`, `KEYS[2]=chatRate`, `ARGV[1]=minIntervalMs`, `ARGV[2]=maxPerMinute`, `ARGV[3]=windowMs=60000`）：
    ```lua
    if redis.call('EXISTS', KEYS[1]) == 1 then return -2 end
    local count = redis.call('INCR', KEYS[2])
    if count == 1 then redis.call('PEXPIRE', KEYS[2], ARGV[3]) end
    if count > tonumber(ARGV[2]) then return -1 end
    redis.call('SET', KEYS[1], '1', 'PX', ARGV[1])
    return 1
    ```
  - `like_rate_limit.lua`（`KEYS[1]=likeRate`, `ARGV[1]=maxPerMinute`, `ARGV[2]=windowMs`）：
    ```lua
    local count = redis.call('INCR', KEYS[1])
    if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[2]) end
    if count > tonumber(ARGV[1]) then return -1 end
    return count
    ```
  - `LiveRateLimiterServiceImpl` 行为：chat 脚本返回 `1`→`ALLOWED`，`-1`→`RATE_LIMITED`，`-2`→`TOO_FAST`；like 脚本返回 `-1`→`false`，`>=1`→`true`；捕获 `DataAccessException` → `metrics.rateLimitDegraded()`，chat 返回 `ALLOWED`、like 返回 `true`（fail-open）。脚本参数一律以字符串传入：chat `String.valueOf(minIntervalMs), String.valueOf(maxPerMinute), "60000"`；like `String.valueOf(maxPerMinute), "60000"`。key 顺序与上面一致。

- [x] **Step 1: 写失败测试**

`LiveModerationServiceImplTest`：
```java
// LiveProperties props = new LiveProperties(); props.getModeration().setBlockedWords(List.of("坏词", "spam")); props.getModeration().setMaxMessageLength(500);
// new LiveModerationServiceImpl(props, metrics)
@Test void stripsControlCharsAndTrims() { assertEquals("hello world", service.sanitize("  he\u0007llo\n world  ")); }
@Test void blockedWordIsCaseInsensitive() { assertThrows(BusinessException.class, () -> service.validate("this is SPAM")); }
@Test void exactlyMaxLengthIsAllowedAndOverIsRejected() { String ok = "a".repeat(500); assertDoesNotThrow(() -> service.validate(ok)); assertThrows(IllegalArgumentException.class, () -> service.validate("a".repeat(501))); }
@Test void emptyConfigBlocksNothing() { /* blockedWords 默认空：validate("任何内容") 不抛 */ }
```
`LiveRateLimiterServiceImplTest`：
```java
// 使用 mock StringRedisTemplate，脚本用 new DefaultRedisScript<>(..., Long.class) 实例（可手动构造传给 service，或直接用 config bean 的实例）
@Test void chatAllowedWhenLuaReturnsOne() {
    when(redis.execute(eq(chatScript), eq(List.of("live:chat:last:{tenant}:1:u1", "live:chat:rate:{tenant}:1:u1")),
            eq("2000"), eq("20"), eq("60000"))).thenReturn(1L);
    assertEquals(ALLOWED, service.checkChat(1L, "u1"));
}
@Test void chatMapsMinusOneToRateLimitedAndMinusTwoToTooFast() { /* 分别返回 -1L / -2L 断言映射 */ }
@Test void likeRejectedWhenLuaReturnsMinusOne() { /* false */ }
@Test void redisFailureFailsOpenAndCountsDegraded() { when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenThrow(new RedisConnectionFailureException("down")); assertEquals(ALLOWED, service.checkChat(1L,"u1")); assertTrue(service.checkLike(1L,"u1")); assertEquals(1.0, registry.counter("live.ratelimit.degraded").count()); }
```
（测试中 `TenantContextHolder.setTenantId(TENANT)`，key 里的 `{tenant}` 换成真实 UUID 字符串；Mockito 对 varargs 用 `any()` 时按实际编译签名写，必要时用 `ArgumentMatchers.<Object>any()` 或精确 `eq` 值匹配。）

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest="LiveModerationServiceImplTest,LiveRateLimiterServiceImplTest" -f com.scm.parent/pom.xml`
Expected: 编译失败（类/接口不存在）。

- [x] **Step 3: 实现**

实现 `ILiveModerationService`/`LiveModerationServiceImpl`、`ILiveRateLimiterService`/`LiveRateLimiterServiceImpl`、`LiveRedisScriptsConfig` 与两个 Lua 文件。`LiveRateLimiterServiceImpl` 用 `@Qualifier("chatRateLimitScript")` / `@Qualifier("likeRateLimitScript")` 注入脚本；`SimpleMeterRegistry` 在测试里直接 new。

- [x] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live -Dtest="LiveModerationServiceImplTest,LiveRateLimiterServiceImplTest" -f com.scm.parent/pom.xml`
Expected: 全部 PASS。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/service ecom/live/src/main/java/com/cognora/ecom/live/config/LiveRedisScriptsConfig.java ecom/live/src/main/resources/lua/live ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveModerationServiceImplTest.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveRateLimiterServiceImplTest.java
git commit -m "feat(live): add moderation and redis rate limiters"
```

---

### Task 3: 弹幕 DTO、发送治理、事件广播与内部写接口

**Files:**
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/LiveMessageView.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/domain/dto/InternalMessageRequest.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveMessageService.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveMessageServiceImpl.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/controller/LiveMessageController.java`
- Modify: `platform/common/web/src/main/java/com/cognora/platform/common/security/config/ApiAccessControlProperties.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveMessageServiceImplTest.java`
- Test: `platform/common/web/src/test/java/com/cognora/platform/common/security/config/ApiAccessControlLivePathsTest.java`

**Interfaces:**
- Consumes: `LiveEventBroadcaster`（Task 1）、`ILiveModerationService`、`ILiveRateLimiterService`（Task 2）
- Produces:
  - `LiveMessageView`（`@Data @Accessors(chain = true)`）：`Long id`、`Long roomId`、`String userId`、`String nickname`、`String content`、`String type`、`Long productId`、`LocalDateTime createdAt`、`String clientMsgId`（`@JsonInclude(JsonInclude.Include.NON_NULL)`，仅 WS 上行转发的弹幕回显，供前端乐观 UI 对账）；`id/roomId/productId` 都加 `@JsonSerialize(using = ToStringSerializer.class)`；静态方法 `LiveMessageView from(LiveMessage message)`。
  - `InternalMessageRequest`（`@Data`）：`String userId`、`String nickname`、`String content`、`String clientMsgId`。
  - `ILiveMessageService` 变为：
    ```java
    List<LiveMessageView> listLatest(Long roomId, Long afterId, int limit);
    LiveMessageView post(Long roomId, String content, String type, Long productId, String userId, String nickname);
    LiveMessageView postInternal(Long roomId, InternalMessageRequest request);
    ```
  - `LiveMessageServiceImpl` 构造依赖：`LiveRoomMapper`、`ILiveRateLimiterService`、`ILiveModerationService`、`LiveEventBroadcaster`。
    - `post` 顺序：`sanitize` → `validate`（空/长度/敏感词）→ 房间存在且 `LIVE`（否则 `IllegalStateException("Room is not live: " + status)`，保持现有语义）→ `rateLimiter.checkChat(roomId, userId)`：`TOO_FAST` → `new BusinessException(429, HttpStatus.TOO_MANY_REQUESTS, "CHAT_TOO_FAST")`，`RATE_LIMITED` → `new BusinessException(429, HttpStatus.TOO_MANY_REQUESTS, "CHAT_RATE_LIMITED")` → 保存 → `broadcaster.publish(LiveEventType.MESSAGE, roomId, LiveMessageView.from(message))` → 返回 view。
    - `postInternal`：校验 `request != null` 与 `StringUtils.hasText(request.getUserId())`（否则 `IllegalArgumentException("userId is required")`），其余走与 `post` 相同的治理+落库+广播逻辑，`type` 固定 `LiveStatuses.MESSAGE_CHAT`，`nickname` 空时默认 `"观众"`；构造出的 `LiveMessageView` 设置 `view.setClientMsgId(request.getClientMsgId())` 后再 `broadcaster.publish(...)` 并返回（事件载荷因此携带 `clientMsgId`）。
    - `listLatest` 返回 `List<LiveMessageView>`（保持原 afterId/limit 逻辑）。
  - `LiveMessageController`：`list` 返回 `List<LiveMessageView>`；`post` 返回 `LiveMessageView`；新增
    ```java
    @PostMapping("/rooms/{roomId}/messages/internal")
    public LiveMessageView internalPost(@PathVariable Long roomId, @RequestBody InternalMessageRequest request)
    ```
    不加 `@PreAuthorize`、不加 `@AuditLog`（服务间 HMAC 通道）。
  - `ApiAccessControlProperties.internalSignaturePaths` 追加 `"/api/v1/live/rooms/*/messages/internal"`。

- [x] **Step 1: 写失败测试**

`LiveMessageServiceImplTest`（Mockito，构造 `new LiveMessageServiceImpl(roomMapper, rateLimiter, moderation, broadcaster)`，`ReflectionTestUtils.setField(service, "baseMapper", messageMapper)`）：
```java
@Test void blockedMessageIsRejectedWithoutSaving() { /* moderation.validate 抛 BusinessException("MESSAGE_BLOCKED") → assert 400 且 messageMapper.insert 未调用 */ }
@Test void rateLimitedChatReturns429WithCode() { /* rateLimiter.checkChat 返回 TOO_FAST → BusinessException code 429, message "CHAT_TOO_FAST"; save/publish 未调用 */ }
@Test void postedMessageIsBroadcastAsView() { /* 房间 LIVE、限流 ALLOWED、insert 返回值 1 → 断言 result.id 存在、broadcaster.publish(MESSAGE, roomId, view) 被调用 */ }
@Test void postRejectsNonLiveRoom() { /* 房间 PENDING → IllegalStateException，rateLimiter 未调用 */ }
@Test void internalPostRejectsBlankUserId() { /* IllegalArgumentException */ }
@Test void internalPostEchoesClientMsgIdInViewAndBroadcast() {
    // moderation ALLOWED、limiter ALLOWED、房间 LIVE、insert 返回 1；request.clientMsgId="m1"
    // 断言 result.getClientMsgId()=="m1" 且 broadcaster.publish 收到的 view 也带 "m1"
}
@Test void liveMessageViewJsonHidesTenantAndSerializesIdsAsStrings() throws Exception {
    LiveMessage m = new LiveMessage().setId(123L).setRoomId(9L).setUserId("u1").setNickname("n")
            .setContent("hi").setType("CHAT").setCreatedAt(LocalDateTime.of(2026,1,1,0,0));
    ObjectMapper om = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    String json = om.writeValueAsString(LiveMessageView.from(m));
    assertTrue(json.contains("\"id\":\"123\"")); assertTrue(json.contains("\"roomId\":\"9\""));
    assertFalse(json.contains("tenantId"));
    assertFalse(json.contains("clientMsgId")); // null 时被 NON_NULL 省略
}
```
`ApiAccessControlLivePathsTest`（`platform/common/web`）：断言 `new ApiAccessControlProperties().getInternalSignaturePaths()` 包含 `"/api/v1/live/rooms/*/messages/internal"`。

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveMessageServiceImplTest -f com.scm.parent/pom.xml`
Run: `& $mvn test -pl ../platform/common/web -Dtest=ApiAccessControlLivePathsTest -f com.scm.parent/pom.xml`
Expected: 编译/断言失败。

- [x] **Step 3: 实现**

按 Interfaces 实现；`post` 与 `postInternal` 共用一个私有 `doPost(...)` 方法以免重复。注意 `LiveMessage` 的 `productId` 为 `null` 时 allowed。

- [x] **Step 4: 运行测试确认通过**

两条上面的命令都应 PASS（`platform/common/web` 需要先 `& $mvn install -DskipTests -pl ../platform/common/web -am -f com.scm.parent/pom.xml` 或直接 `-pl ../ecom/live -am` 解析）。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/LiveMessageView.java ecom/live/src/main/java/com/cognora/ecom/live/domain/dto/InternalMessageRequest.java ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveMessageService.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveMessageServiceImpl.java ecom/live/src/main/java/com/cognora/ecom/live/controller/LiveMessageController.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveMessageServiceImplTest.java platform/common/web/src/main/java/com/cognora/platform/common/security/config/ApiAccessControlProperties.java platform/common/web/src/test/java/com/cognora/platform/common/security/config/ApiAccessControlLivePathsTest.java
git commit -m "feat(live): govern chat posts, expose message views and internal write endpoint"
```

---

### Task 4: 点赞热 key 聚合、限流与降级

**Files:**
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveLikeService.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveLikeServiceImpl.java`
- Create: `ecom/live/src/main/resources/lua/live/like_incr.lua`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/config/LiveRedisScriptsConfig.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveRoomService.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveRoomServiceImpl.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/controller/LiveRoomController.java`
- Modify: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveRoomServiceImplTest.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveLikeServiceImplTest.java`

**Interfaces:**
- Consumes: `ILiveRateLimiterService`、`LiveRedisKeys`、`LiveProperties`、`LiveMetrics`、`LiveEventBroadcaster`（Task 1/2）
- Produces:
  - `ILiveLikeService`：
    ```java
    long like(Long roomId, String userId);   // 限流通过后本地自增并返回当前总数
    long currentTotal(Long roomId);          // Redis 基线 + 本地未刷新增量
    void initRoom(Long roomId, long dbLikeCount);
    void flushPending();                     // @Scheduled 批量 INCRBY
    long forceFlush(Long roomId);            // 同步刷该房间并返回总数
    void reset(Long roomId);                 // 删除本地计数器与 Redis 房间计费键
    ```
  - `like_incr.lua`（`KEYS[1]=likeTotal`, `ARGV[1]=delta`, `ARGV[2]=ttlSeconds=86400`）：
    ```lua
    local total = redis.call('INCRBY', KEYS[1], ARGV[1])
    if total == tonumber(ARGV[1]) then redis.call('EXPIRE', KEYS[1], ARGV[2]) end
    return total
    ```
    `LiveRedisScriptsConfig` 增加 `@Bean("likeIncrScript") DefaultRedisScript<Long>`。
  - `LiveLikeServiceImpl`（`@RequiredArgsConstructor @Slf4j @Service`）依赖：`StringRedisTemplate`、`@Qualifier("likeIncrScript") RedisScript<Long>`、`ILiveRateLimiterService`、`LiveEventBroadcaster`、`LiveMetrics`、`LiveProperties`；内部 `ConcurrentHashMap<String, RoomCounter>`（key=`tenant:room`；`AtomicLong current` + `AtomicLong pending`）。
    - `like`：`if (!rateLimiter.checkLike(roomId, userId)) { metrics.rateLimitRejected("like"); throw new BusinessException(429, HttpStatus.TOO_MANY_REQUESTS, "LIKE_TOO_FAST"); }`；取 `counterFor(roomId)`（首次从 `GET live:like:total` 初始化 `current`，读失败抛 `DataAccessException` 交给上层降级）；`total = counter.current.incrementAndGet(); counter.pending.incrementAndGet();`；`SADD live:like:dirty {tenant}:{room}`；节流广播：`SET live:like:bcast NX PX properties.like.broadcastThrottleMs` 成功才 `broadcaster.publish(LiveEventType.LIKE, roomId, new LikePayload(total))`；返回 `total`。
    - `flushPending()`：`@Scheduled(fixedDelayString = "${cognora.live.like.batch-flush-interval-ms:200}")`；遍历 counters，`delta = pending.getAndSet(0)`，`delta > 0` 时执行 `likeIncrScript`；**失败时 `pending.addAndGet(delta)` 后记 warn**（不丢增量）；整体耗时记入 `metrics.likeBatchFlush(Duration)`（`finally` 中记录）。
    - `forceFlush(roomId)`：同上同步刷该房间；返回 `counter.current.get()`（Redis 失败时返回本地值并记 warn）。
    - `initRoom(roomId, dbLikeCount)`：`SET live:like:total = dbLikeCount`（EX `properties.presence.peakTtlSeconds`），覆盖本地 counter 为 `current=dbLikeCount, pending=0`。
    - `reset(roomId)`：移除本地 counter，`DEL live:like:total/ live:like:bcast / live:like:rate:*`（rate 按用户无法枚举，仅删 total/bcast），`SREM live:like:dirty`。
    - `currentTotal(roomId)`：若本地有 counter 直接返回 `counter.current.get()`；否则 `GET live:like:total`（缺失返回 0）。
  - `ILiveRoomService.like` 签名改为 `long like(Long roomId, String userId);`；`LiveRoomServiceImpl` 依赖新增 `ILiveLikeService likeService`（保持在 `ILivePresenceService` 之前/之后按此顺序：`LiveProductMapper productMapper, ILiveLikeService likeService, ...`，Task 5 还会再加）。
    - `like(roomId, userId)`：`LiveRoom room = requireRoom(roomId); if (!ROOM_LIVE.equals(room.getStatus())) throw new BusinessException(409, HttpStatus.CONFLICT, "ROOM_NOT_LIVE");` 然后 `try { return likeService.like(roomId, userId); } catch (DataAccessException e) { log.warn(...); 走现有 UPDATE like_count = COALESCE(like_count,0)+1; LiveRoom r = getById(roomId); return r == null || r.getLikeCount() == null ? 0L : r.getLikeCount(); }`（降级路径与旧行为一致）。
  - `LiveRoomController.like`：`String userId = SecurityUtils.requireCurrentUserUuid().toString(); return roomService.like(roomId, userId);`

- [x] **Step 1: 写失败测试**

`LiveLikeServiceImplTest`（mock `StringRedisTemplate`、`RedisScript`、`ILiveRateLimiterService`、`LiveEventBroadcaster`；用 `SimpleMeterRegistry` 建 `LiveMetrics`；`TenantContextHolder` 设置/清理）：
```java
@Test void likeRejectsWhenRateLimited() { /* checkLike=false → BusinessException 429 "LIKE_TOO_FAST"；无 redis 写入 */ }
@Test void likeIncrementsLocallyAndBroadcastsThrottled() { /* initRoom(1L, 100); 两次 like → 返回 101/102；只有第一次 SET NX 成功 → broadcaster.publish(LIKE,1L,new LikePayload(101)) 只调一次 */ }
@Test void flushPendingSendsDeltaAndRestoresOnFailure() {
    // 正常：init 100，like 2 次，flushPending → execute(likeIncrScript, [live:like:total:...:1], "2", "86400")
    // 失败：execute 抛 RedisConnectionFailureException → 再 flushPending 时重新尝试 delta=2（证明未丢失）
}
@Test void forceFlushReturnsCurrentTotal() { /* init 10; like → 11; forceFlush → 11 */ }
@Test void currentTotalReadsRedisWhenNoLocalCounter() { /* opsForValue.get 返回 "55" → 55L */ }
```
更新 `LiveRoomServiceImplTest setUp` 为新构造参数；新增：
```java
@Test void likeFallsBackToDatabaseIncrementWhenRedisUnavailable() {
    when(roomMapper.selectById(1L)).thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));
    when(likeService.like(1L, "u1")).thenThrow(new RedisConnectionFailureException("down"));
    when(roomMapper.selectById(1L)).thenReturn(new LiveRoom().setId(1L).setStatus("LIVE").setLikeCount(5L));
    assertEquals(6L, roomService.like(1L, "u1")); // 断言 update(...like_count + 1...) 被调用
}
@Test void likeRejectsNonLiveRoom() { /* 返回 BusinessException 409 ROOM_NOT_LIVE */ }
```

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest="LiveLikeServiceImplTest,LiveRoomServiceImplTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [x] **Step 3: 实现**

按 Interfaces 实现；`@EnableScheduling` 在 Task 5 统一加到 `LiveServiceApplication`，本 Task 的 `@Scheduled` 方法无需测试上下文即可被单测直接调用。

- [x] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live -Dtest="LiveLikeServiceImplTest,LiveRoomServiceImplTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveLikeService.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveLikeServiceImpl.java ecom/live/src/main/resources/lua/live/like_incr.lua ecom/live/src/main/java/com/cognora/ecom/live/config/LiveRedisScriptsConfig.java ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveRoomService.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveRoomServiceImpl.java ecom/live/src/main/java/com/cognora/ecom/live/controller/LiveRoomController.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl
git commit -m "feat(live): add redis-backed like aggregation with rate limit and db fallback"
```

---

### Task 5: 在线人数汇总、定时回写与房间生命周期

**Files:**
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/PresenceSnapshot.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILivePresenceService.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LivePresenceServiceImpl.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/LivePresenceFlushTask.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/LiveServiceApplication.java`（加 `@EnableScheduling`）
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveRoomServiceImpl.java`
- Modify: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveRoomServiceImplTest.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LivePresenceServiceImplTest.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/realtime/LivePresenceFlushTaskTest.java`

**Interfaces:**
- Consumes: `LiveRedisKeys`、`LiveProperties`、`LiveEventBroadcaster`、`LiveMetrics`、`ILiveLikeService`、`ILivePresenceService`
- Produces:
  - `record PresenceSnapshot(int online, int peak, boolean degraded)`
  - `ILivePresenceService`：
    ```java
    PresenceSnapshot snapshot(Long roomId); // 永不抛；Redis 异常返回 (0,0,true)
    int online(Long roomId);                // snapshot(roomId).online()
    void activateRoom(Long roomId, int dbPeak); // startRoom：SET peak=dbPeak, SET online=0, DEL presence，SADD active:rooms
    void deactivateRoom(Long roomId);       // end/remove：清理 presence+beat、DEL online、SREM active:rooms
    ```
    `snapshot` 实现：`ZRANGE live:presence:{t}:{r} 0 -1` 取全部 node；对每个 node `score = ZSCORE`，若 `EXISTS live:presence:beat:{t}:{r}:{node}` 为真则累加 `score.intValue()`，否则 `ZREM` 该 node；peak = `max(online, GET live:peak 解析失败/缺失为 0)`；捕获 `DataAccessException` → `(0,0,true)`。
  - `LivePresenceFlushTask`（`@Component @RequiredArgsConstructor @Slf4j`，字段：`StringRedisTemplate`、`ILivePresenceService`、`ILiveLikeService`、`LiveRoomMapper`、`LiveEventBroadcaster`、`LiveProperties`、`LiveMetrics`，`private final String instanceId = UUID.randomUUID().toString()`）：
    - `@Scheduled(fixedDelayString = "${cognora.live.presence.flush-interval-ms:30000}") public void flush()`
    - 流程：`SET live:flush:lock instanceId NX PX properties.presence.flushLockMs` 失败即返回；`SMEMBERS live:active:rooms`；对每个 `tenant:roomId`（用 `split(":", 2)` 解析，非法跳过）：`TenantContextHolder.setTenantId(UUID.fromString(tenant))` 后 try/finally `clear()`：
      1. `snapshot = presenceService.snapshot(roomId)`；`degraded` 则跳过该房间。
      2. 写 redis `peak = max(snapshot.peak, online)`（`SET live:peak {t}:{r} <peak> EX peakTtlSeconds`）。
      3. `roomMapper.update(null, new LambdaUpdateWrapper<LiveRoom>().eq(LiveRoom::getId, roomId).setSql("viewer_count = " + snapshot.online()).setSql("peak_viewer_count = GREATEST(COALESCE(peak_viewer_count, 0), " + snapshot.peak() + ")"))`。
      4. `prev = GET live:online`；`SET live:online = online`；若 `prev` 缺失/与 `online` 不同且 `SET live:viewer:bcast NX PX onlineBroadcastThrottleMs` 成功 → `broadcaster.publish(LiveEventType.VIEWER_COUNT, roomId, new ViewerCountPayload(online, snapshot.peak()))`。
      5. `long likeTotal = likeService.currentTotal(roomId)`，`roomMapper.update(... setSql("like_count = GREATEST(COALESCE(like_count, 0), " + likeTotal + ")"))`，`SREM live:like:dirty {tenant}:{room}`；该步 `DataAccessException` 只 warn 不影响在线数。
    - 计时：`metrics.presenceFlush(Duration)`（`finally` 里记录）。
  - `LiveRoomServiceImpl` 构造依赖最终为：`LiveProductMapper productMapper, ILiveLikeService likeService, ILivePresenceService presenceService, LiveEventBroadcaster broadcaster`（`@RequiredArgsConstructor` 自动生成）。
    - `view(roomId)`：`LiveRoom room = requireRoom(roomId); if (!ROOM_LIVE.equals(room.getStatus())) return 0; return presenceService.online(roomId);`（不再写 DB）。
    - `startRoom`：状态仍允许 `PENDING`/`ENDED → LIVE`；设 `status=LIVE, startedAt=now, endedAt=null, viewerCount=0`，`updateById`；`presenceService.activateRoom(id, room.getPeakViewerCount() == null ? 0 : room.getPeakViewerCount())`；`likeService.initRoom(id, room.getLikeCount() == null ? 0L : room.getLikeCount())`；`broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, id, new RoomStatusPayload(LIVE, startedAt, null))`。
    - `endRoom`：状态校验后取 `PresenceSnapshot snap = presenceService.snapshot(id)`，`long likeTotal = 0; try { likeTotal = likeService.forceFlush(id); } catch (DataAccessException e) { log.warn(...); }`；`room.setStatus(ENDED); setEndedAt(now); setUpdatedAt(now); setViewerCount(0); setPeakViewerCount(Math.max(max(oldPeak, snap.peak()), snap.online())); setLikeCount(Math.max(oldLike, likeTotal)); updateById(room)`；`presenceService.deactivateRoom(id); likeService.reset(id);`；`broadcaster.publishAfterCommit(ROOM_STATUS, id, new RoomStatusPayload(ENDED, room.getStartedAt(), endedAt))`。
    - `removeRoom`：先 `presenceService.deactivateRoom(id); likeService.reset(id);` 再删商品与房间（Redis 失败不阻塞删除，catch `DataAccessException` 记 warn）。

- [x] **Step 1: 写失败测试**

`LivePresenceServiceImplTest`：
```java
@Test void snapshotSumsLiveNodesAndPrunesExpired() {
    // zset.range → Set.of("node-a","node-b"); score("node-a")=5.0, hasKey(beat a)=true → +5
    // score("node-b")=3.0, hasKey(beat b)=false → zset.remove(presenceKey,"node-b")
    // valueOps.get(peakKey) 返回 "7" → snapshot(…)= (5, 7, false)
}
@Test void snapshotReturnsDegradedOnRedisFailure() { /* 任何 redis 调用抛 RedisConnectionFailureException → (0,0,true) */ }
@Test void activateRoomSetsPeakAndClearsPresence() { /* 断言 set(peakKey, "12", ttl), set(onlineKey, "0"), delete(presenceKey), add(activeRooms, tenant+":1") */ }
```
`LivePresenceFlushTaskTest`：
```java
@Test void skipsWhenLockNotAcquired() { /* setIfAbsent=false → 无后续 redis/db 调用 */ }
@Test void updatesDbAndPublishesWhenOnlineChanged() { /* lock=true; members={tenant:1}; snapshot=(10,10,false); GET online 缺失 → publish(VIEWER_COUNT,1L,new ViewerCountPayload(10,10)) 被调用；roomMapper.update 被调用一次(snapshot) + 一次(for like) */ }
@Test void doesNotBroadcastWhenThrottled() { /* SET viewer:bcast returns false → publish 未调用 */ }
```
更新 `LiveRoomServiceImplTest`：新构造参数；新增 `view`（LIVE 返回 presence 值；PENDING 返回 0 且不调 presence）、`startRoom`（调用 activateRoom/initRoom + 广播 ROOM_STATUS）、`endRoom`（写回看/峰值/点赞、deactivate、reset、广播 ENDED）、`viewDoesNotWriteDatabase`（`roomMapper.update` 未调用）。

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest="LivePresenceServiceImplTest,LivePresenceFlushTaskTest,LiveRoomServiceImplTest" -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [x] **Step 3: 实现**

按 Interfaces 实现；注意 `LiveRoomServiceImpl.update`（MyBatis-Plus `ServiceImpl.update`）在单测里依赖 mock 的 `baseMapper`，`endRoom` 用 `updateById(room)` 以便 `when(roomMapper.updateById(any())).thenReturn(1)` 可断言；`setSql` 里的数字都是 int/long 拼接，无注入面。

- [x] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live -Dtest="LivePresenceServiceImplTest,LivePresenceFlushTaskTest,LiveRoomServiceImplTest" -f com.scm.parent/pom.xml`
Expected: PASS。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/PresenceSnapshot.java ecom/live/src/main/java/com/cognora/ecom/live/service/ILivePresenceService.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LivePresenceServiceImpl.java ecom/live/src/main/java/com/cognora/ecom/live/realtime/LivePresenceFlushTask.java ecom/live/src/main/java/com/cognora/ecom/live/LiveServiceApplication.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveRoomServiceImpl.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl ecom/live/src/test/java/com/cognora/ecom/live/realtime/LivePresenceFlushTaskTest.java
git commit -m "feat(live): track online presence, flush to db and publish room lifecycle events"
```

---

### Task 6: 一次性 WS 票据与豁免路径

**Files:**
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/WsTicketResponse.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/realtime/WsTicketPayload.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveTicketService.java`
- Create: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveTicketServiceImpl.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/controller/LiveRoomController.java`
- Modify: `platform/common/web/src/main/java/com/cognora/platform/common/security/config/ApiAccessControlProperties.java`
- Modify: `platform/common/web/src/test/java/com/cognora/platform/common/security/config/ApiAccessControlLivePathsTest.java`
- Test: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveTicketServiceImplTest.java`

**Interfaces:**
- Consumes: `LiveRoomMapper`、`StringRedisTemplate`、`ObjectMapper`、`LiveProperties`、`LiveRedisKeys`
- Produces:
  - `record WsTicketResponse(String ticket, long expiresIn, String wsPath)`
  - `record WsTicketPayload(String tenantId, String userId, Long roomId, long exp)`（`exp` 为 epoch millis）
  - `ILiveTicketService`：`WsTicketResponse issue(Long roomId, String userId);`
  - `LiveTicketServiceImpl`：校验 `roomId`/`userId` 非空（否则 `IllegalArgumentException`）；`roomMapper.selectById(roomId)` 不存在 → `IllegalArgumentException("Room not found: " + roomId)`；状态非 `LIVE` → `new BusinessException(409, HttpStatus.CONFLICT, "ROOM_NOT_LIVE")`；生成 `ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(32 随机字节 SecureRandom)`；`exp = System.currentTimeMillis() + properties.ticket.ttlSeconds * 1000L`；`SET live:ws:ticket:{ticket} <JSON payload> PX ttlSeconds*1000`；返回 `new WsTicketResponse(ticket, ttlSeconds, "/ecom-live-realtime/ws?roomId=" + roomId)`。
  - `LiveRoomController` 新增（放在 `like` 之后）：
    ```java
    @Operation(summary = "签发实时连接票据", description = "买家进入直播中房间时换取 60 秒一次性 WebSocket 票据。")
    @PostMapping("/rooms/{roomId}/ws-ticket")
    public WsTicketResponse wsTicket(@PathVariable Long roomId) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        return ticketService.issue(roomId, userId);
    }
    ```
    不加 `@PreAuthorize`、不加 `@AuditLog`；`LiveRoomController` 构造函数增加 `ILiveTicketService ticketService`。
  - `ApiAccessControlProperties.exemptPaths` 追加 `"/api/v1/live/rooms/*/ws-ticket"`（放在现有 live 豁免组内）。网关受众白名单与路由改动统一在 Phase 2。

- [x] **Step 1: 写失败测试**

`LiveTicketServiceImplTest`：
```java
@Test void issuesTicketForLiveRoom() {
    // room LIVE, redis.opsForValue() mock → issue(1L,"u1")
    // 断言 ticket 非空、长度 43（32 字节 base64url 无填充）、expiresIn=60、wsPath="/ecom-live-realtime/ws?roomId=1"
    // verify(redis.opsForValue()).set(eq(LiveRedisKeys.wsTicket(ticket)), jsonCaptor.capture(), eq(Duration.ofSeconds(60)))
    // 断言 JSON 含 tenantId/userId/roomId/exp，exp 在 (now+55s, now+65s)
}
@Test void rejectsNonLiveRoom() { /* PENDING → BusinessException 409，message 含 ROOM_NOT_LIVE，无 redis 写入 */ }
@Test void rejectsUnknownRoom() { /* null → IllegalArgumentException */ }
```
`ApiAccessControlLivePathsTest` 追加断言 `getExemptPaths()` 包含 `"/api/v1/live/rooms/*/ws-ticket"`。

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveTicketServiceImplTest -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [x] **Step 3: 实现**

按 Interfaces 实现；`LiveTicketServiceImpl` 用注入的 `ObjectMapper` 序列化 `WsTicketPayload`（`ObjectMapper` 由 Boot 提供，测试里用 `JsonMapper.builder().addModule(new JavaTimeModule()).build()`）。

- [x] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveTicketServiceImplTest -f com.scm.parent/pom.xml`
Run: `& $mvn test -pl ../platform/common/web -Dtest=ApiAccessControlLivePathsTest -f com.scm.parent/pom.xml`
Expected: PASS。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/WsTicketResponse.java ecom/live/src/main/java/com/cognora/ecom/live/realtime/WsTicketPayload.java ecom/live/src/main/java/com/cognora/ecom/live/service/ILiveTicketService.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveTicketServiceImpl.java ecom/live/src/main/java/com/cognora/ecom/live/controller/LiveRoomController.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveTicketServiceImplTest.java platform/common/web/src/main/java/com/cognora/platform/common/security/config/ApiAccessControlProperties.java platform/common/web/src/test/java/com/cognora/platform/common/security/config/ApiAccessControlLivePathsTest.java
git commit -m "feat(live): issue one-time websocket tickets"
```

---

### Task 7: 打赏榜 SQL 聚合与支付成功事件

**Files:**
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/mapper/LiveTipMapper.java`
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/LiveTipRankItem.java`（加 `@NoArgsConstructor`）
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveTipServiceImpl.java`
- Modify: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveTipServiceImplTest.java`

**Interfaces:**
- Consumes: `LiveEventBroadcaster`、`LiveMessageView`
- Produces:
  - `LiveTipMapper`：
    ```java
    @Select("SELECT user_id, SUM(amount) AS total_amount, SUM(quantity) AS quantity, COUNT(*) AS tip_count "
          + "FROM live_tip WHERE room_id = #{roomId} AND status = 'PAID' "
          + "GROUP BY user_id ORDER BY total_amount DESC LIMIT #{limit}")
    List<LiveTipRankItem> selectRank(@Param("roomId") Long roomId, @Param("limit") int limit);
    ```
    （租户条件由 `TenantInterceptor` 自动追加；结果列靠 `map-underscore-to-camel-case` 映射到 `userId/totalAmount/quantity/tipCount`。）
  - `LiveTipRankItem`：保留 `@Data @AllArgsConstructor`，增加 `@NoArgsConstructor`。
  - `LiveTipServiceImpl` 构造依赖：`LiveRoomMapper roomMapper, LiveGiftMapper giftMapper, LiveMessageMapper messageMapper, LiveEventBroadcaster broadcaster`。
    - `rank(roomId, limit)`：校验 `roomId` 非空；`int max = Math.max(1, Math.min(limit, MAX_RANK_SIZE)); return baseMapper.selectRank(roomId, max);`（删除内存聚合）。
    - `markPaid`：在 `messageMapper.insert(message)` 之后追加 `broadcaster.publishAfterCommit(LiveEventType.MESSAGE, tip.getRoomId(), LiveMessageView.from(message))`（`message` 已回填 `id`）。

- [x] **Step 1: 写失败测试**

在 `LiveTipServiceImplTest` 中更新 `setUp` 构造参数并新增/改造：
```java
@Test void rankDelegatesToMapperAggregationAndClampsLimit() {
    List<LiveTipRankItem> rows = List.of(new LiveTipRankItem("u1", new BigDecimal("12.00"), 2, 2));
    when(tipMapper.selectRank(10L, 50)).thenReturn(rows);
    assertEquals(rows, service.rank(10L, 999));
    verify(tipMapper).selectRank(10L, 50);
    verify(tipMapper, never()).selectList(any());
}
@Test void markPaidPublishesGiftMessageAfterCommit() {
    // 既有成功路径（PENDING tip、金额匹配）跑通后：
    // 断言 broadcaster.publishAfterCommit(MESSAGE, roomId, LiveMessageView) 被调用，view.type=GIFT 且无 tenantId
}
```
（现有测试里 `new LiveTipServiceImpl(roomMapper, giftMapper, messageMapper)` 改为四参构造。）

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveTipServiceImplTest -f com.scm.parent/pom.xml`
Expected: 编译失败或断言失败（`selectRank` 不存在）。

- [x] **Step 3: 实现**

按 Interfaces 实现；`LiveTipServiceImpl` 用 `@RequiredArgsConstructor`，`@DubboReference` 字段保持原样。

- [x] **Step 4: 运行测试确认通过**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveTipServiceImplTest -f com.scm.parent/pom.xml`
Expected: PASS。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/mapper/LiveTipMapper.java ecom/live/src/main/java/com/cognora/ecom/live/domain/vo/LiveTipRankItem.java ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveTipServiceImpl.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveTipServiceImplTest.java
git commit -m "feat(live): aggregate tip ranking in sql and broadcast paid gifts"
```

---

### Task 8: 商品讲解事件、应用装配与全量校验

**Files:**
- Modify: `ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveProductServiceImpl.java`
- Modify: `ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveProductServiceImplTest.java`
- Modify: `ecom/live/src/main/resources/application.yml`

**Interfaces:**
- Consumes: `LiveEventBroadcaster`、`ProductPinPayload`
- Produces:
  - `LiveProductServiceImpl` 构造依赖：`LiveRoomMapper roomMapper, LiveEventBroadcaster broadcaster`。
    - `pin(id, pinned)`：`updateById(link)` 之后 `broadcaster.publishAfterCommit(LiveEventType.PRODUCT_PIN, link.getRoomId(), new ProductPinPayload(link.getId(), link.getProductId(), pinned))`。
  - `ecom/live/src/main/resources/application.yml` 追加（`spring` 同级顶层）：
    ```yaml
    cognora:
      live:
        moderation:
          blocked-words: ${LIVE_BLOCKED_WORDS:}
        chat:
          min-interval-ms: 2000
          max-per-minute: 20
        like:
          max-per-minute: 30
          batch-flush-interval-ms: 200
          broadcast-throttle-ms: 1000
        presence:
          online-broadcast-throttle-ms: 5000
          beat-ttl-seconds: 15
          peak-ttl-seconds: 86400
          flush-lock-ms: 5000
          flush-interval-ms: 30000
        ticket:
          ttl-seconds: 60
    ```
    （`flush-interval-ms` 供 `@Scheduled` 的 placeholder 默认值使用，配置属性类无需该字段也可绑定，Boot 默认忽略未知字段；若 `LiveProperties.Presence` 想显式声明 `flushIntervalMs = 30000` 亦可。）

- [x] **Step 1: 写失败测试**

在 `LiveProductServiceImplTest` 更新 `setUp` 构造参数并新增：
```java
@Test void pinPublishesProductPinEventAfterCommit() {
    // pin(5L, true) 成功路径（link id=5, roomId=7, productId=9）
    // verify(broadcaster).publishAfterCommit(eq(PRODUCT_PIN), eq(7L), eq(new ProductPinPayload(5L, 9L, true)))
}
```

- [x] **Step 2: 运行测试确认失败**

Run: `& $mvn test -pl ../ecom/live -Dtest=LiveProductServiceImplTest -f com.scm.parent/pom.xml`
Expected: 编译失败。

- [x] **Step 3: 实现**

按 Interfaces 修改实现、测试与 `application.yml`。

- [x] **Step 4: 运行整模块测试确认全部通过**

Run: `& $mvn test -pl ../ecom/live -f com.scm.parent/pom.xml`
Expected: BUILD SUCCESS，现有 5 个测试类 + 新增测试全部 PASS。
Run: `& $mvn test -pl ../platform/common/web -Dtest=ApiAccessControlLivePathsTest -f com.scm.parent/pom.xml`
Expected: PASS。

- [x] **Step 5: Commit**

```powershell
git add ecom/live/src/main/java/com/cognora/ecom/live/service/impl/LiveProductServiceImpl.java ecom/live/src/test/java/com/cognora/ecom/live/service/impl/LiveProductServiceImplTest.java ecom/live/src/main/resources/application.yml
git commit -m "feat(live): broadcast product pin events and wire live realtime config"
```

---

## 完成标准（Phase 1）

- `mvn test -pl ../ecom/live -f com.scm.parent/pom.xml` 全绿。
- 新端点：`POST /api/v1/live/rooms/{roomId}/ws-ticket`；内部端点：`POST /api/v1/live/rooms/{roomId}/messages/internal`（HMAC）；`POST /rooms/{id}/view` 返回当前在线、`POST /rooms/{id}/like` 走 Redis 限流聚合。
- 事件已发布到 `live:events:{tenant}:{room}`，payload 形状与 spec §8.3/§10 一致，供 Phase 2 的 `ecom-live-realtime` 直接消费。
- Redis 键名与 spec §11 完全一致（Phase 2 依赖同一套 key）。
- 无数据库迁移、无权限种子变更。

## 实施记录（2026-12-24）

已按本计划完成实现，分支 `feat/live-realtime-phase1`：

- 提交：`44e39592`（事件模型/配置/治理/限流）、`2f27c516`（弹幕视图与内部写接口）、`0bca1531`（点赞/在线/生命周期/票据）、`03ae27ff`（打赏榜 SQL 与礼物/讲解事件）、`1e833c42`（安全路径/权限脚本/映射产物）。
- 验证：`mvn test -f com.scm.parent/pom.xml -pl ../ecom/live` → **Tests run: 82, Failures: 0, Errors: 0**（14 个测试类，含原有 5 个全部绿色）；`ApiAccessControlLivePathsTest` 5/5（含真实请求路径的 Ant 规则匹配断言）；`permission_annotation_map.py --check`、`check_permission_annotation_drift.py`（errors=0）、`test_permission_rules_conformance.py`（11 tests OK）全部通过。
- 评审修复（2026-12-24，commit `40cdb2da` 及后续测试补充）：点赞改为 `current + pending` 模型（先 `current` 后 `pending`，消除 flush 与点赞并发时的重复计数；未 flush 前不再每赞 `SADD` 全局 dirty 集合，改为 flush 成功后标记）；`initRoomIfAbsent` 为部署前已 LIVE 的房间（含 `045` 种子房间 `930000000000000301`）用数据库 `like_count` 补齐 Redis 基线；`ensureActiveRoom` 在 `view`/`like`/`ws-ticket` 首次互动时把现有 LIVE 房间登记进 `live:active:rooms`，让回写任务能扫描到；补充 `LiveProperties` 绑定测试（逗号敏感词、空字符串占位）与 `ProductPinPayload` 字符串 ID 序列化测试；敏感词匹配对配置词做 trim。
- 计划外但必需的配套（已落地）：`platform/common/web` 的 `SecurityConfig.permitAll` 加入 `/api/v1/live/rooms/*/messages/internal`；两份 Python 权限脚本同步新增路径；重新生成 `2026-11-12-permission-mapping.json` / `permission-catalog-gaps.md`；`docs/api/ecom-platform.md` 与 `044_ecom_live_permissions.sql` 仅补说明，不新增权限行。
- 实现细节修订：`LivePresenceFlushTask` 仅在广播节流成功时推进 `live:online`（避免节流丢弃最终在线数），`live:online` TTL 1h，`flushLockMs` 默认 30s；点赞采用 `base + pending` 模型避免多实例/回退双计；所有事务内事件统一 `publishAfterCommit`；非 `LIVE` 的弹幕/点赞/票据返回 409 `ROOM_NOT_LIVE`，票据 Redis 失败返回 503 `TICKET_UNAVAILABLE`；`startRoom/endRoom/removeRoom` 的 Redis 副作用失败不阻断 DB 提交；`@EnableScheduling` 已加到 `LiveServiceApplication`。
- 遗留（Phase 2）：网关 `security.audience.mall-allowed-paths` 尚未包含 `/ecom-live/**`，买家商城令牌经网关取票仍需 Phase 2 补受众路径；Phase 1 的端到端验收用管理台令牌或直连服务。晚到连接错过 `ENDED` 事件的问题在 Phase 2 处理。

## 后续计划

- Phase 2：`ecom/live-realtime` WebFlux/Netty 实时网关、`platform/gateway` WS 路由与 permitAll、docker-compose/k8s/CI 产物。
- Phase 3：`cognora-aura-web`（克隆到 `D:\ProgramProject\cognora-aura-web`）接入 `useLiveRoomSocket`、重连补洞、降级轮询、Vitest/Playwright、压测脚本与容量报告。
