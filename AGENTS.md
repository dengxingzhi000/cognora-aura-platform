# AGENTS.md

Working notes for AI agents in this repository. Everything below was verified
against the code and config — if it conflicts with the code, trust the code and
fix this file in the same change.

## Build

**There is no root `pom.xml`.** Every Maven command needs
`-f com.scm.parent/pom.xml`; that parent POM declares four domain aggregators
under `../platform`, `../scm`, `../ecom` and `../lms`.

```bash
mvn install -f bom/pom.xml                                     # install internal BOM (once per clone)
mvn clean install -f com.scm.parent/pom.xml                    # full build
mvn clean install -DskipTests -f com.scm.parent/pom.xml        # fast build
mvn test -pl ../scm/order/service -f com.scm.parent/pom.xml    # one module's tests
mvn test -pl ../scm/order/service -Dtest=OrderServiceTest -f com.scm.parent/pom.xml
mvn verify -Djacoco.skip=false -f com.scm.parent/pom.xml       # coverage gates ON
```

### Maven gotchas

1. **`-pl` paths are relative to `com.scm.parent/`.** `-pl scm/order/service`
   fails with *"Could not find the selected project in the reactor"* — use
   `-pl ../scm/order/service` (this is what CI does), or `cd` into the module
   and run Maven there (its POM resolves the parent via `../pom.xml`).
2. **Fresh clone:** the four aggregators import `cognora-bom`, so run
   `mvn install -f bom/pom.xml` before any other Maven command. The
   `platform/common/*` artifacts are also absent from `~/.m2`, so add `-am`
   (or run a full `install` first) or dependency resolution fails.
3. **`jacoco.skip=true`** is set in the parent POM — plain `mvn verify` does *not*
   enforce the 70% line / 60% branch gates. Pass `-Djacoco.skip=false`.

### `spring-boot-maven-plugin` is skipped by default

The parent POM sets `<skip>true</skip>` on `spring-boot-maven-plugin` (so the
`platform/common/*` libraries are not repackaged into fat jars). Deployable modules
override it with `<skip>false</skip>` — **copy that override into any module you
add**, otherwise `mvn spring-boot:run` exits 0 without starting the app,
`mvn package` produces a plain jar, and the Dockerfile
(`COPY service/target/*.jar app.jar`) fails.

`lms-tms-service`, `scm-supplier-service` and `scm-warehouse-service`
had controllers but no `@SpringBootApplication` class until
`*ServiceApplication` was added to each; they are deployable again, so a clean
`mvn install` repackages all of them.

Repackaging replaces the installed main artifact, so any service that another
module compiles against must keep the plain jar installed: give it
`<classifier>exec</classifier>` and make its Dockerfile copy the exec jar
explicitly (`COPY service/target/*-exec.jar app.jar`), because two jars now sit
in `target/` and `COPY *.jar app.jar` fails with "cannot copy to
non-directory". `platform-inventory-service` and `platform-audit-service` are that case —
`scm-order`'s tests import `com.cognora.platform.inventory.*` (dropping the classifier
broke `mvn test-compile` in CI) and `platform-auth` depends on `platform-audit-service`
(without the classifier its 149 MB boot jar was nested into platform-auth's fat jar,
duplicating `org.springframework.boot.loader.**` and `META-INF/services`
entries on the classpath).

### Toolchain

`java` is on `PATH` (`C:\Users\Deng\.jdks\graalvm-jdk-21.0.8`, JDK 21) but
`mvn` is **not**. Root `build.bat` and `mvnw.bat` hard-code that JDK plus a
Maven 3.9.16 under `~/.m2/wrapper/dists/...` — machine-specific paths, so
`mvnw.bat` only works on the original dev box. To run Maven by hand, call that
`mvn.cmd` directly or put Maven 3.9.x on `PATH`.

## Running the stack

```bash
docker-compose up -d                                             # infra
docker compose --profile agent up -d --build                     # + Agent BFF/runtimes
set PGPASSWORD=admin123 && cd scripts\db && init-all-databases.bat
```

The `.bat` leaves `tenant_id` off six business databases — see
[Database](#database) below before using it.

### Agent integration

`platform-agent` (8217) is the only public Java entry point for the two agent
runtimes. The gateway strips `/platform-agent` and the BFF exposes
`/api/v1/agent/**`; enterprise-agent (8762) and browser-agent (4320) remain
private services. The BFF resolves tenant/user/role from JWT, applies the
endpoint permission catalog and audit annotations, then calls runtimes with
the V3 contract below.
All three services must share `API_SECRET_INTERNAL_SERVICE` (>=32 chars).
Runtime calls use HMAC-SHA256-V3 over method, path, sorted query, body hash,
trusted tenant/user/role, platform-token hash, device id and idempotency key.
Only enterprise calls receive the user's platform JWT/device headers; SCM tools
use that delegated identity and never fall back to the shared account.
`platform-agent` owns the `platform_agent_task` projection in `db_agent`
(Flyway history `flyway_history_agent`) for unified task/approval history.
Runtime schemas live in `db_agent` / `db_browser_agent`; permission seed is
`scripts/db/seed/035_agent_permissions.sql`. The UI route is
`/{locale}/platform-agent` in the separate web repository.

Start order matters: **infra → Gateway (8761) → Auth (8106) → System (8081) →
business services.** A service started before Nacos is healthy cannot register;
one started before `platform-system` cannot resolve permission lookups over Dubbo.

## Deployment

The stack is deployed with `docker-compose.yml` on a **remote VM**, not on the
dev box. The password already reads as a pointer to the password manager — keep
it that way.

| | |
|---|---|
| Host | `192.168.0.121` |
| User | `root` |
| Password | 见密码管理器条目 `cognora-aura-platform / prod-vm`（不写进仓库） |

```bash
ssh root@192.168.0.121
cd <repo> && docker-compose up -d          # infra (default profile)
docker-compose --profile ecommerce up -d   # + the e-commerce services
```

Two things to know before deploying:

- **The compose file is infra + the e-commerce layer only.** The default profile
  brings up Nacos, PostgreSQL, Redis (+sentinel), Kafka, RabbitMQ,
  Elasticsearch, Seata, XXL-Job, Sentinel, Prometheus/Grafana, SkyWalking,
  PgBouncer, schema-registry and ClickHouse. The `ecommerce` profile adds
  `ecom-member`, `ecom-promotion`, `ecom-payment`, `ecom-order-center`,
  `ecom-mall`, `ecom-fulfillment`, `ecom-search`, `ecom-analytics` and
  `ecom-live`. The core
  services (gateway, auth, system, product, inventory, order, …) are **not** in
  the compose file — they run as JVM processes.
- **Secrets come from the environment, never from the image.** `docker-compose.yml`
  interpolates `POSTGRES_USER`, `POSTGRES_PASSWORD`, `REDIS_PASSWORD`,
  `RABBITMQ_PASSWORD`, `XXLJOB_MYSQL_PASSWORD`, `GRAFANA_PASSWORD` and
  `NACOS_AUTH_*`; docker-compose auto-loads a `.env` sitting next to the
  compose file for those. The e-commerce containers then get `DB_HOST`,
  `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST` and `NACOS_SERVER` as container
  env vars. The core services read their own Spring placeholders
  (`${DB_PASSWORD:...}`, `${API_SECRET_WEB_APP:}`, `${IDENTITY_SIGNATURE_SECRET:}`,
  …) — `.env.example` lists the full set. Never commit that `.env`.

## Ports

Read from each module's `application.yml`.

| Service | Port | Service | Port |
|---------|------|---------|------|
| Gateway | 8761 | Finance | 8208 |
| Auth | 8106 | Message | 8215 |
| System | 8081 | Approval | 8209 |
| Product | 8201 | Audit | 8210 |
| File | 8214 | Notify | 8211 |
| Inventory | 8202 | Tenant | 8212 |
| Order | 8203 | Document | 8213 |
| Warehouse | 8204 | Mall | 8301 |
| Logistics | 8205 | Member | 8302 |
| Supplier | 8206 | Promotion | 8303 |
| Purchase | 8207 | Payment | 8304 |
| Agent BFF | 8217 | Order-Center | 8305 |
| | | Fulfillment | 8306 |
| | | Search | 8307 |
| | | Analytics | 8308 |
| | | Live | 8309 |

**No port collisions remain.** Four used to exist and are fixed in the config
itself (do not re-add the old numbers): `platform-message` → **8215**
(`platform-approval` keeps 8209); `schema-registry` publishes host **18081**
(container 8081) so `platform-system` can own 8081; Grafana publishes host
**13000** (container 3000) so the `cognora-aura-web` dev server can own 3000;
`alertmanager` publishes host **9094** (container 9093) so Kafka can own 9093.
`scripts/ci/check_port_conflicts.py` fails the build if a new one appears.

Infra: Nacos 8848 (+9848/9849), Redis 6379, PostgreSQL 5432, PgBouncer 6432,
Kafka 9092/9093, RabbitMQ 5672/15672, Elasticsearch 9200, ClickHouse 8123,
Seata 8091, XXL-Job 8088, Sentinel 8858, Prometheus 9090, SkyWalking UI 8090.
Redis is deliberately **not** exposed on the host in `docker-compose.yml` —
port 6379 on the deploy VM belongs to another project's container; business
services reach the platform Redis over the `scm-network` alias.

## Module layout

- **Domain reactors**: `platform/` (common libraries plus gateway, auth, system,
  tenant, audit, notify, file, document, message, approval, product, inventory),
  `scm/` (order, warehouse, purchase, supplier, finance), `ecom/` (member,
  promotion, payment, order-center, mall, search, fulfillment, analytics),
  `lms/` (tms).
- **Service modules** follow an `api/` + `service/` split: `api/` holds the
  Dubbo RPC interfaces and DTOs, `service/` is the deployable Spring Boot app.
- **Flat modules**: `platform/auth`, `platform/gateway`, `platform/agent` (one Maven module each).
- **`platform/common/`** — `core`, `data`, `data-rw`, `data-rw-stub`, `cache`,
  `web`, `system-contract`, `monitoring`, `integration`, `decision-matrix`,
  `decision-engine`, `security/{core,api}`.
- **前端** — 已拆分到独立仓库
  [`cognora-aura-web`](https://github.com/dengxingzhi000/cognora-aura-web)，
  不再位于本仓库或父 POM 中。
- **Not part of this build** — directory traps for search tools:
  `enterprise-agent/` is a separate nested git repo
  (`cognora-enterprise-agent`, a Python/FastAPI project, untracked by this
  repo's git index). `browser-agent-spike/` is another independent Node/Playwright
  repo. The stale `.wt-sys-master/` worktree copy of this repo
  was removed; if a duplicate tree reappears there, it is a fresh worktree
  checkout and should be excluded when grepping/globbing.

Package roots are `com.cognora.platform.*`, `com.cognora.scm.*`,
`com.cognora.ecom.*` and `com.cognora.lms.*` (e.g.
`com.cognora.scm.order.controller`,
`com.cognora.platform.common.response.ApiResponse` in `platform/common/core`);
groupId is `com.cognora`. The Java packages were renamed away from `com.frog`, but the
**Spring config prefixes were not** — `@ConfigurationProperties` still use
`cognora.security.headers`, `cognora.security.sql-filter`,
`cognora.security.https-redirect`, `cognora.security.api-filter` and `cognora.mybatis`.
New YAML must keep using `cognora.*`.

## Patterns that shape the code

### Multi-tenant isolation (four layers, all in `platform/common/core`)

1. `TenantFilter` (`OncePerRequestFilter`, `HIGHEST_PRECEDENCE + 10`) reads the
   tenant UUID from the `X-Tenant-Id` header (or `Tenant-Id`, or the `tenantId`
   query param) and sets it on the context. If it is missing and
   `cognora.tenant.required=true` (the default) it throws `TenantParseException`.
   It clears the context in a `finally`.
2. `TenantContextHolder` is a plain `ThreadLocal<UUID>`. Prefer
   `getRequiredTenantId()` — `getTenantId()` returns `null` silently.
3. `TenantInterceptor` (MyBatis) rewrites every SELECT/UPDATE/DELETE to append
   `<alias_or_table>.tenant_id = '<uuid>'`. It is registered by
   `TenantMybatisAutoConfiguration` (listed in `platform/common/core`'s
   `AutoConfiguration.imports`) and can be switched off per service with
   `cognora.tenant.sql-isolation=false`. Details that matter when you touch it:
   - **Ordering is load-bearing.** `MybatisPlusConfig.mybatisPlusInterceptor`
     carries `@Order(0)` and the tenant plugin `@Order(LOWEST_PRECEDENCE)`;
     MyBatis wraps plugins in registration order, so the tenant rewrite must be
     *outermost* — that is what makes the pagination `*_mpCount` SQL carry the
     predicate too (verified on the dev VM).
   - The column is qualified with the FROM alias, and statements without a
     `FROM` table (`SELECT 1`, derived tables) are skipped instead of failing.
   - INSERT is deliberately not rewritten: `AuditMetaObjectHandler` fills the
     `tenantId` field on the entity.
   - Skipped tables = the tenant registry plus the framework tables whose schema
     the platform does not own (`undo_log`, `flyway_schema_history`, `qrtz_*`,
     `xxl_job_*`, `act_*`, `flw_*`). Add to that set with
     `cognora.tenant.exclude-tables` (a trailing `*` matches a prefix).
   - Known holes: only the driving table of a JOIN gets the predicate (it logs a
     warning), and a subquery in `FROM` is not filtered.
   - The two `db_audit` log tables are filtered: they carry `tenant_id` via
     Track A (`028_add_tenant_id_columns.sql`, also applied to `db_audit` by
     `init-all-databases.sh`) and Track B (inline in `005_db_audit.sql`), and
     both entities declare a `fill = FieldFill.INSERT` `TenantId` field. An
     existing `db_audit` must have Track A applied, or every audit read fails
     with `column "tenant_id" does not exist`.
   - A service only enforces this after it is rebuilt against the current
     `platform/common/core`; verified live on `scm-order` and `platform-audit`.
4. `AsyncTenantAutoConfiguration` publishes a `tenantAwareTaskExecutor` bean
   that propagates the tenant context into `@Async` threads. Any other executor
   loses it — wrap work in `TenantContextHolder.executeInTenantContext(...)`.

`TenantProperties` is constructor-bound: with the extra convenience constructor
it must keep `@ConstructorBinding` on the canonical one, or every service fails
at startup with *"No default constructor found"*. Defaults
(`failOnParseError=true`, `required=true`,
`excludePaths=/actuator/**,/v3/api-docs/**`) live in that record;
no service overrides them.

### Audit trail

- `@AuditLog` (platform/common/web) is intercepted by the shared `SysAuditLogAspect`,
  registered by `AuditLogAutoConfiguration` — not by component scanning, so it
  also applies to services that only scan their own package (platform-auth).
  Every service except platform-audit delivers through `SysAuditServiceClient`
  (`POST /sys-audit-log`): the Nacos service id defaults to `platform-audit`
  and can be overridden with `COGNORA_AUDIT_SERVICE_ID` — set it to
  `scm-audit` only to talk to an older deployment still registered under that
  name (wrong id ⇒ every report fails and the delivery-failed metric climbs).
  The RestClient interceptor
  forwards `X-Tenant-Id` and the caller's JWT, so the row lands in the caller's
  tenant. platform-audit persists directly.
- **The audit log is append-only and has no HTTP delete route.** `POST
  /sys-audit-log` is the service-to-service write channel and is guarded by
  `AuditWriteRequestGuard` (platform-audit): it verifies the shared HMAC signature
  (`X-Timestamp`/`X-Nonce`/`X-Signature`/`X-App-Id`, HMAC-SHA256 over
  timestamp+nonce+appId+uri+sorted query params, 5 minute clock-skew window)
  and rejects anything unsigned with 403 through
  `SecurityErrorResponseWriter`. The guard normalises the path before
  comparing it (matrix parameters stripped, percent-decoded, trailing slash
  dropped) because Spring matches on the *parsed* path — a raw
  `getRequestURI()` comparison let `/sys-audit-log;x=1` through.
  `POST /sys-sensitive-operation-log` was removed with it; the only producer is
  `SysAuditLogServiceImpl.recordSensitiveOperation`.
- **The signing secret is shared and mandatory.**
  `InternalSignatureSecretResolver` (platform/common/web) resolves it from
  `security.signature.app-secrets.internal-service` →
  `API_SECRET_INTERNAL_SERVICE` → `security.feign.secret-key` →
  `API_SECRET_INTERNAL_SECRET`, first non-blank wins. The signer
  (`RestClientRequestSignatureInterceptor`) and the verifier
  (`AuditWriteRequestGuard`) go through that one class, so they cannot drift.
  `AuditWriteSecurityValidator` makes **the audit service refuse to start** when the
  secret is blank or still a shipped placeholder — otherwise the write channel
  would be protected by a public constant. Set `API_SECRET_INTERNAL_SERVICE` to
  the same random value (>= 32 chars) on every service that reports audit
  records; `docker-compose.yml` and the k8s manifests pass it from
  `scm-secrets` / `.env`. The k8s Secret ships the placeholder `changeme`,
  which the validator rejects on purpose.
- **Delivery is best-effort.** `RemoteSysAuditLogService` logs and swallows any
  failure, and the aspect swallows the sink's exceptions in `finally`. A
  committed high-risk operation can therefore have no audit row when platform-audit is
  unreachable, and login/logout audits have no (or a revoked) token to forward.
  Fail-closed pre-writing or routing through the outbox is an open decision, not
  existing behaviour. One refinement: a **connection-level** failure is retried
  exactly once after ~150 ms, reusing the same record `nonce` (idempotent via
  the unique `request_nonce` index, `migrations/audit_004`); timeouts are not
  retried.
- **Watch the two audit metrics.** `security_audit_delivery_failed_total` on
  each caller counts swallowed delivery failures, and
  `security_audit_write_rejected_total` on platform-audit counts rejected writes
  (logged at ERROR with the caller id and remote address). A non-zero value on
  either means auditing has stopped on that path.
- Records with `riskLevel >= 3` (password reset, role/permission grant, delete,
  lock, force logout) are additionally mirrored into
  `sys_sensitive_operation_log` by `SysAuditLogServiceImpl.record()`; that table
  has no other producer, so without this it stays empty. A mirror is skipped
  when the record has no `userId` (`user_id` is NOT NULL) and never loses the
  general audit row.
- `AuditMetaObjectHandler` only fills properties the entity actually declares
  (`tenantId`, `createTime`, `updateTime`, `createBy`, `updateBy`, `deleted` are
  all optional) — append-only tables like the two audit logs and the join tables
  rely on that; `TenantId`/`String`/`UUID` tenant fields are each handled.
- `SysSensitiveOperationLog.realName` / `.deptName` are
  `@TableField(exist = false)`: `db_audit` has no such columns, and mapping them
  broke every read of that table.
- **Write endpoints are annotated across all four domains.** `@AuditLog` now
  covers the write endpoints of ecom/scm/platform/lms — 305 annotations added on
  top of the pre-existing ones (ecom +34, scm +145, platform +114, lms-tms +12;
  404 in total). The exemption list is the default value of
  `ApiAccessControlProperties` (`platform/common/web`): `whitelist` /
  `exemptPaths` / `exemptPathExclusions` / `internalSignaturePaths` /
  `signatureOrPermissionPaths`. Exempt endpoints carry **neither** annotation —
  an `@AuditLog` or an `@PreAuthorize` there breaks service-to-service calls,
  payment callbacks and the search index. An endpoint with **no row in the
  permission catalog** deliberately carries **no `@PreAuthorize`** either; those
  endpoints are listed in the gap report
  `docs/superpowers/specs/2026-11-12-permission-catalog-gaps.md` and are already
  denied by `ApiAccessControlFilter` (`API_NOT_REGISTERED`), so not annotating
  them changes nothing. `scripts/ci/check_permission_annotation_drift.py` runs in
  CI and fails the build when an `@PreAuthorize` code drifts from the catalog or
  an exempt endpoint carries an annotation.

### 权限解析（短 Token 之后）与生产密钥守卫

- **访问令牌不再内嵌权限清单**（一个租户管理员有数百条权限码，token 会涨到约
  26KB，超过浏览器单 cookie 的 ~4KB 上限）。`JwtAuthenticationFilter` 逐请求调用
  `PermissionService.findAllPermissionsByUserId` 解析，成功后挂到请求属性
  `cognora.security.permissions-resolved`，`ApiAccessControlFilter` 复用它
  （`security.access.permissions.reused`），每请求一次查询而不是两次。
- **失败语义是「拒绝」，写进了契约**：需要权限的路由在权限服务不可用时返回
  `503 PERMISSION_SERVICE_UNAVAILABLE`（不是静默降级为「仅角色」，也不是 403）；
  只有明确不需要权限的路由（`whitelist` / `exemptPaths` / 已验签的服务间通道，
  例如登出、会话自助、改密、支付回调）才继续。完整契约见
  `docs/security/PERMISSION_RESOLUTION_CONTRACT.md`。
- **旧 token** 仍带 `permissions` 声明，命中即用，但**不**标记为已解析，端点级校验
  仍会自己做一次权威查询——撤销的权限不会因为 token 未过期而继续生效。
- **启动守卫**（`platform/common/web` 的 `StartupSecretValidator`，网关的
  `SecurityConfigurationValidator`）拒绝用仓库里公开的占位密钥启动：生产类 profile
  （`prod*`/`staging`/`uat`/**`kubernetes`**/`k8s`）下 `jwt.secret` 是占位符或短于
  64 字节即启动失败；非生产下只有打包在 `application.yaml` 里的那个 dev 默认值允许
  （打 WARN），k8s 清单 / `.env.example` 的值仍然拒绝。`cognora.security.secrets.strict`
  可显式收紧或放宽。k8s 清单与 docker-compose 的 ecom 服务都会注入 `JWT_SECRET` 与
  `API_SECRET_INTERNAL_SERVICE`。
- **订单中心置「已支付」只有一条路，且已闭环**：`POST /api/v1/orders/{orderNo}/pay` 只认服务间
  HMAC 签名（`internalSignaturePaths`），必须带 `paidAmount`（要与订单 `payableAmount` 相等）与
  `transactionId`；不带金额/交易号的旧口径已删除（`OrderCenterPaymentContractTest` 会失败）。
  调用方是 `ecom-payment` 的 `SignedOrderPaidNotifier`：`PaymentPaidListener` 在支付事务
  **提交之后**（`@TransactionalEventListener(AFTER_COMMIT)`）通过带签名的 `@LoadBalanced
  RestClient` 回调。用事件而非事务内直接调用，是为了避免「本地事务回滚但订单已被推进」；
  回调失败只记 `ORDER_PAID_NOT_DELIVERED` + ERROR，不打断支付（钱已到账），由对账补偿。
  两侧契约由 `OrderPaidNotificationContractTest`（支付侧）与 `OrderCenterPaymentContractTest`
  （订单侧）共同锁死。

### Datasource routing (`@DS`)

`@DS("user"|"org"|"permission"|"approval"|"audit"|"notify")` (baomidou
dynamic-datasource) routes to the matching `db_*` database. Only `platform-system`
uses it, and it is the only service with a live `spring.datasource.dynamic`
block (`primary: user`, `strict: true` — an unknown `@DS` value throws).
`platform-gateway` declares `spring.datasource.dynamic.enabled: false` to switch the
starter off. Every other service has a single plain `spring.datasource.url` —
but the e-commerce layer **shares** databases instead of owning one:
`ecom-member`→`db_user`, `ecom-payment`→`db_finance`,
`ecom-mall` and `ecom-order-center`→`db_order`, `ecom-fulfillment`→`db_warehouse`
(there is no `db_member`/`db_payment`/`db_mall`), so seeding or altering one of
those DBs touches several services.

### E-commerce admin endpoints and their permission rules

The 23 `ecom/*` tables that had no Java code until this round now have
entity/mapper/service/controller CRUD: seller shops + product display + review
replies + favorites + browsing history (mall), bundles/tiered pricing/
recommendation log/A/B tests (promotion), channel config + reconciliation
(payment), order payment/logistics/state history/event/split (order-center),
3PL/dropship/routing rules (fulfillment).

- `ApiAccessControlProperties` exempts whole prefixes — `/api/v1/mall/cart/**`,
  `/api/v1/mall/reviews/**`, `/api/v1/members/**`, `/api/v1/promotions/**`,
  `/api/v1/payments/*` and `/api/v1/search/products/**`. **Endpoints under those
  prefixes must not carry `@PreAuthorize`**: `scripts/ci/check_permission_annotation_drift.py`
  reports it as an error. Promotion admin endpoints therefore only keep
  `@AuditLog` and rely on the login session, same as `CouponController`.
- Payment channel config and reconciliation live at `/api/v1/payment-channels`
  and `/api/v1/payment-reconciliations`, **not** under `/api/v1/payments`:
  that prefix is exempt and a 3-segment template there (`/payments/{id}/status`)
  overlaps `/payments/channels/{id}`, so the runtime candidate permission sets
  would collide.
- New endpoints are registered in `scripts/db/seed/036_ecom_admin_permissions.sql`
  (one permission code per `(api_path, http_method)`, unique code names per path —
  `hasAnyAuthority` is only needed where catalog rows genuinely overlap).
  The second batch (seller page, admin favourites/history under
  `/api/v1/mall/member-activity/**`, order items) is
  `scripts/db/seed/043_ecom_admin_permissions_batch2.sql`. Two overlaps make
  `hasAnyAuthority` mandatory there: `/api/v1/mall/sellers/page` vs
  `/api/v1/mall/sellers/{sellerId}`, and ecom-order-center's
  `/api/v1/orders/{orderNo}/items` vs scm-order's `/api/v1/orders/{id}/items`
  (same URL space after the gateway strips the service prefix).
  After adding/renaming a controller run
  `python scripts/tools/permission_annotation_map.py` so the committed
  `docs/superpowers/specs/2026-11-12-permission-mapping.json` stays in sync.
- Demo data: `scripts/db/seed/037`–`042` write member/mall/promotion/payment/
  order-center/fulfillment rows with fixed IDs and a delete-then-insert pattern.
  `oc_order` is partitioned by `created_at`, so `041` creates the surrounding
  monthly partitions before inserting.
- 直播域（`ecom/live`）的前端在 `cognora-aura-web`：`/ecommerce/live-rooms`、
  `live-products`、`live-gifts`、`live-reviews`、`live-tips` 五个薄壳页，
  组件是 `features/ecommerce/components/live-*-manage.tsx`，接口前缀
  `/ecom-live/api/v1/live`（**不是** `scm-*` 别名——那个开关默认关闭）。浏览器直连
  网关时 `security.signature.whitelist` 必须有 `/ecom-live/**`，否则被验签过滤成 401；
  该前缀也不在 `mall-allowed-paths` 里，商城令牌访问买家侧端点会先被受众策略拒绝。
  买家侧直播间是 `/shop/live/{id}`（`features/shop/components/shop-live-room.tsx`，弹幕走
  `messages?afterId` 轮询、打赏走 `tips` + `tips/{tipNo}` 状态轮询）。直播 6 张表的
  主键是 18 位雪花 ID，超出 JS 安全整数范围，实体已用 `@JsonSerialize(ToStringSerializer)`
  按字符串返回——前端契约里的 id 一律是 `string`，不要用 `Number()` 往返转换。
- Promotion admin config lives under the exempt `/api/v1/promotions/**` prefix,
  so coupon templates (`/coupon-templates/**`) and flash-sale administration
  (`/flash-sales/page|{id}`) keep `@AuditLog` only. Buyer self-service favourites
  and browsing history stay login-only and self-scoped; the admin cross-user
  reads are `/api/v1/mall/member-activity/{favorites,history}/page` and do carry
  `@PreAuthorize`. Fulfilment routing (`/routing-rules/resolve`) now evaluates
  `conditions_json` (`all`/`any` groups, `eq/ne/gt/gte/lt/lte/in/nin/contains/exists`);
  a missing context field never matches, so an empty context only hits
  condition-less rules.

### Read-write separation

`@Master` / `@Slave` live in `platform/common/data-rw`
(`com.cognora.platform.common.data.rw.annotation`); `platform/common/data-rw-stub` is a
no-op variant for editions without replicas. Query services → `@Slave`, command
services → `@Master`. **The whole auto-configuration is gated on
`spring.datasource.rw.enabled=true`.** The **platform-product form is now the
standard form**: `spring.datasource.dynamic.enabled=false` (baomidou
dynamic-datasource off) plus a `spring.datasource.rw.*` block with
`default-target: MASTER` and one group per service. Seven services run it —
`platform-product` (group `product`, `db_product`) plus the six Phase 1
activations: `scm-order` (`order`, `db_order`), `platform-inventory`
(`inventory`, `db_inventory`), `scm-warehouse` (`warehouse`, `db_warehouse`),
`scm-supplier` (`supplier`, `db_supplier`), `scm-purchase` (`purchase`,
`db_purchase`), `lms-tms` (`logistics`, `db_logistics`). Every other service
keeps the inert single-datasource behaviour. The slave URL defaults to
`${DB_SLAVE_HOST:${DB_HOST:localhost}}`, so **with no replica the reads hit the
primary** — no replica infrastructure is needed to run it. All seven expose the
`readwrite` actuator endpoint (`GET /actuator/readwrite`), and each of the six
Phase 1 services pins the YAML shape with a `ReadWriteApplicationConfigTest`
(CI never boots a Spring context, so that static test is the only automated
guard). Routing semantics, fallback and observability are documented in
`docs/guides/READ_WRITE_SEPARATION_GUIDE.md`; the VM verification checklist is
in `docs/operations/OPERATIONS_MANUAL.md` (`scm-order` still ships an
unactivated `application-readwrite.yml` template).

### CQRS

Cross-database work belongs in `service/query/` and `service/command/`. The
`*CrossDatabaseQueryService` classes exist only in `platform-system`
(`User`/`Role`/`Dept`/`PermissionCrossDatabaseQueryService`). There are no
cross-database joins anywhere in the codebase.

### Distributed transactions

Seata AT mode via `@GlobalTransactional`. Every database needs an `undo_log`
table (`scripts/db/microservices/020_undo_log_tables.sql`).

### Inventory hot path

Redis Lua only — `platform/common/cache/src/main/resources/lua/inventory/`
(`deduct_stock.lua`, `add_stock.lua`, `seckill.lua`). Never query PostgreSQL in
a hot path. Reservation timeout is 900s (auto-release).

### Caching

Two-level: Caffeine (L1) → Redis (L2) in `platform/common/cache`. Inventory stays
Redis-only with a short TTL (~30s).

### Order status transitions

Enum state machine in
`scm/order/service/src/main/java/com/cognora/scm/order/domain/entity/OrderStatus.java`
(`canTransitionTo()` / `validNextStatuses()`), enforced inside the aggregate
(`OrdOrder.transitionTo()`). **Not** Spring State Machine — that dependency is
declared in the parent POM but unused.

`PENDING_PAYMENT → PAID → PENDING_SHIP → SHIPPED → IN_TRANSIT → DELIVERED →
COMPLETED`; `CANCELLED` only from `PENDING_PAYMENT`/`PAID`; `REFUNDING` from
`PAID`..`DELIVERED`; `COMPLETED`/`CANCELLED`/`REFUNDED` are terminal.

For other entity types the generic path is `StatusValidator` in
`platform/common/web`, delegating to `StatusMachineDubboService` in `platform-system`.

### Partitioned tables (PostgreSQL)

UNIQUE constraints must include the partition key:
`ord_order(order_no, create_time)`, `inv_reservation(reservation_no, reserved_at)`,
`sup_purchase_order(purchase_no, create_time)`. Cross-partition uniqueness is
enforced in the application via Redis. `inv_log` (db_inventory, monthly) is
partitioned too — `create-partitions.sh` provisions `ord_order`,
`inv_reservation`, `inv_log` and `sup_purchase_order`.

### Idempotency

Two aspects exist — use the one that matches your module:
`com.cognora.platform.common.lock.IdempotentAspect` (`platform/common/cache`, SpEL key
expression) and `com.cognora.platform.common.security.idempotent.IdempotentAspect`
(`platform/common/web`, `Idempotent-Token` header). Both use Redis with a TTL and
delete the key when the business call fails.

### Error responses

Two `@RestControllerAdvice` beans are scanned by every service, and advice is
picked **per bean, not per method**: the first ordered bean that has *any*
applicable handler wins. So `SecurityRestExceptionHandler` (`platform/common/web`,
`HIGHEST_PRECEDENCE + 10`) must never declare an `Exception` catch-all — doing
so shadows every handler in `GlobalExceptionHandler` (`platform/common/core`), turns
business exceptions into 500s and puts the raw `ex.getMessage()` on the wire
(e.g. `Handler dispatch failed: java.util.ServiceConfigurationError: ...`).
Keep that bean to `AuthenticationException` (the SPA parses its text to detect
the two-factor prompt), `AccessDeniedException` and validation;
`GlobalExceptionHandler` owns everything else, including the catch-all, which
resolves the status from `ErrorResponse` / `@ResponseStatus` (so 404/405 stay
4xx), logs the full stack with the traceId, and returns generic text plus
`X-Request-ID` for 5xx. Exceptions the application authors (`ServiceException`,
`BusinessException`) are the only ones whose messages may reach the client, so
never build one as `"…: " + e.getMessage()`. Failures raised inside the filter
chain bypass advice entirely — answer through
`SecurityErrorResponseWriter` like `JwtAuthenticationFilter` does.

### Other config defaults worth knowing

- MyBatis-Plus soft delete is global: `logic-delete-field: deleted`,
  `logic-delete-value: 1`, `logic-not-delete-value: 0`.
- Kafka bootstrap env vars are inconsistent between services —
  `KAFKA_BOOTSTRAP` (default `localhost:9093`), `KAFKA_SERVERS` (default
  `localhost:9092`) and `KAFKA_HOST`/`KAFKA_PORT` all appear. `.env.example`
  only defines `KAFKA_SERVERS`.
- `scripts/rename-packages.ps1` is the one-off script used for the
  `com.frog` → `com.cognora` package move; there is no live rename workflow.
- Optional subsystems in `platform/common` are off unless a service opts in, because
  each used to break every context when loaded unconditionally:
  `security.uaa.enabled` (OAuth2 authorization server + `CustomUserDetailsService`,
  set in `platform-auth` only), `security.mtls.enabled` (needs `certificates/*.p12`),
  `security.oauth2.pkce.enabled`, `security.permission-checker.enabled`
  (set in `platform-system`), `tenant.quota-checker.enabled`,
  `cognora.cache.two-level.enabled` and `datasync.enabled` (default off since its
  `KafkaTemplate<String,String>` injection can never resolve).
- **There is exactly one way to mark a payment paid, and it is verified.**
  `PaymentCallbackVerifier` checks the channel signature (Alipay RSA2, WeChat
  RSA2 + AES-256-GCM resource), the merchant identity and a 5 minute replay
  window on the callback timestamp (both channels). Only
  `PaymentOrderServiceImpl.handleVerifiedPaymentCallback` may call
  `applyPaid`; it matches channel *and* amount against the stored order. The
  Dubbo API deliberately exposes **no** callback method — there is no
  unauthenticated RPC that can mark a payment paid, because Dubbo calls carry
  no gateway in front of them.
- Payment amounts are normalised to two decimals (`BigDecimal` scale 2) and an
  amount with more than two decimals is rejected rather than silently rounded;
  the channels expect exactly two. The ceiling is
  `PaymentAmount.MAX_AMOUNT` (`99999999.99`).

## Database

### Initialising

```bash
# Windows
set PGPASSWORD=admin123 && cd scripts\db && init-all-databases.bat
# Linux/macOS — different env var names!
export PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 && cd scripts/db && ./init-all-databases.sh
```

The two scripts do **not** use the same variables: the `.bat` reads
`DB_HOST`/`DB_PORT`/`DB_USER` (default `admin`) plus `PGPASSWORD`; the `.sh`
reads `PG_HOST`/`PG_PORT`/`PG_ADMIN_USER` (default `postgres`) plus
`PG_ADMIN_PASSWORD`, which has **no default** — the script fails fast without
it. CI passes `PG_ADMIN_USER=admin` / `PG_ADMIN_PASSWORD=admin123`.

The `.bat` creates 20 databases (including `db_tenant`, `db_agent` and
`db_browser_agent`); the `.sh` creates 19 — it omits `db_tenant`. Neither creates
`db_document` — that needs a manual `CREATE DATABASE` plus its Flyway
migrations. The two Agent runtimes create their own tables on startup; their
schemas remain owned by the independent repositories.

**The `.bat` is behind the `.sh` on tenant_id.** `028_add_tenant_id_columns.sql`
(adds `tenant_id` to the 34 business tables) is only invoked by the `.sh`,
which applies it to `db_product`, `db_inventory`, `db_order`, `db_warehouse`,
`db_logistics`, `db_supplier` and `db_audit`. The `.bat` skips it, and the base
scripts it does run declare `tenant_id` inline only for `db_product`/`db_finance`/
`db_purchase` — so a Windows-initialised `db_order`, `db_inventory`,
`db_warehouse`, `db_logistics`, `db_supplier` or `db_audit` has **no `tenant_id`
column** on its business tables. `scripts/db/ci_validate_tenant_id.sql` fails,
and because `TenantInterceptor` is now registered (see Multi-tenant isolation)
every read of those tables fails at runtime too, with
`column "tenant_id" does not exist` — so a Windows-initialised database must not
be used until the columns are added. After running the `.bat`, apply `028` by
hand to those six databases (or use the `.sh` under WSL/Git Bash).

### Local-development seed data

`scripts/db/seed/` holds fixed-UUID seed SQL for the screens that now consume
real APIs. It is idempotent (upsert / delete-then-insert), creates the current
month's partitions for `ord_order` and `pur_order`, and adds missing
`tenant_id` / `deleted` columns so Windows-initialised databases work too.

```bash
# Windows
set PGPASSWORD=admin123 && cd scripts\db\seed && seed-all.bat

# Linux/macOS / Git Bash
export PGPASSWORD=admin123 && cd scripts/db/seed && ./seed-all.sh
```

The seed uses tenant `019a0aee-0000-7000-8000-000000000002` (`default`), which
is the value already in `cognora-aura-web/.env.local`; point
`NEXT_PUBLIC_DEFAULT_TENANT_ID` at it. It covers tenant, product (7 SPUs /
8 SKUs), inventory (normal/low/out), orders (20 orders over 14 days with all
10 statuses), suppliers, warehouses + inbound/outbound, logistics
waybills/tracking, finance settlements/invoices, purchase orders and the
notification feed.

### Bootstrap SQL vs Flyway

- `scripts/db/microservices/NNN_*.sql` — one-time bootstrap scripts for the
  older services (order, product, inventory, …). The numbering has gaps and
  duplicates (`022` and `028` each appear twice) and the init scripts list the
  files explicitly, so do not assume lexical order.
- `scripts/db/migrations/` (plural — a different directory) is the shared
  incremental track for services **without** per-service Flyway: patches are
  named `<service>_NNN_<topic>.sql` (`finance_001..003`, `lms_001..004`,
  `audit_003/004`, `tenant_003`, plus numbered `00x` platform patches applied
  to `db_permission` etc.). The init scripts wire in only the inventory
  entries (`009`, `013`); the service-prefixed ones are applied by `psql`
  using the command in each file's header, and CI applies `007`+`008`
  inline for the role-scope validations. Treat "did I apply it?" as manual.
- **`data_scope` 有两列两套编码，不要统一成一套**：`sys_role.data_scope`
  是数值码（`SMALLINT`，1=ALL…5=SELF，与 `003_db_permission.sql`、
  `SysUserRoleMapper#MIN(r.data_scope)` 的 `Integer` 映射、种子里的
  `1/3/4`、前端的 `dataScope: number` 一致），`sys_user.data_scope`
  是名称（`VARCHAR`，`ALL/DEPT/DEPT_AND_SUB/SELF/CUSTOM`，对应
  `SysUser#dataScope` 的 `String`）。两者的唯一换算入口是
  `com.cognora.platform.common.constant.DataScopeConstants#nameOf`。
  `004_transform_permission_system_multi_tenant.sql` 曾把角色列写成
  `VARCHAR`，与 `003` 的 `SMALLINT` 冲突（先跑哪个取决于脚本顺序）；
  已改为数值码，`014_data_scope_column_types.sql` 负责把跑歪的现存库
  换算回来，CI 用 `ci_validate_data_scope.sql` 断言两列的类型与取值。
- **Per-service Flyway** at `<domain>/<name>/service/src/main/resources/db/migration/`
  (`V1__*.sql`). Flyway is enabled with `validate-on-migrate: true` and
  `out-of-order: false` — put new per-service schema changes here, not in
  `scripts/db/`.
  Present for analytics, document, file, fulfillment, mall, member, message,
  notify, order-center, payment, product, promotion, supplier, system, tenant
  and warehouse (16 services); `platform/audit`, `platform/inventory` and
  `scm/finance` own only empty dirs. `ecom-analytics` also has
  `resources/clickhouse/V1__*.sql`.
- **Spring Boot 4 split Flyway auto-configuration into `spring-boot-flyway`.**
  A module that declares only `flyway-core` has no auto-configuration and will
  silently never run its migrations (the schema exists but
  `flyway_schema_history` is absent). Declare
  `org.springframework.boot:spring-boot-starter-flyway` **and**
  `org.flywaydb:flyway-database-postgresql` as well — `flyway-core:13.x` ships
  only the H2 and SQLite database plugins, so without the PostgreSQL one the
  service starts and then fails with *"No database found to handle
  jdbc:postgresql…"*.
  **This is now enforced by the build**: `com.scm.parent/pom.xml` runs a
  `maven-antrun-plugin` check that fails any module owning
  `src/main/resources/db/migration/*.sql` without `spring-boot-flyway` on its
  compile classpath. If you add a migration to a module, add the starter too
  or the build fails.
- Every module that owns migrations also needs an explicit `spring.flyway`
  block, because the databases are created by the bootstrap scripts and are
  therefore **non-empty** when Flyway first connects:
  `baseline-on-migrate: true` adopts the existing schema,
  `baseline-version: 0` makes Flyway run the `V1` migration instead of
  skipping it (the default `baseline-version: 1` skips it), and
  `validate-on-migrate: true` + `out-of-order: false` are the platform rules.
  `platform/file` and `platform/message` share `db_system`, so each uses its own history
  table (`flyway_history_file`, `flyway_history_message`) — on the default
  `flyway_schema_history` they would collide on version `1.0.0` with different
  checksums and neither would start.
- Migration files must be idempotent (`CREATE TABLE IF NOT EXISTS`,
  `CREATE INDEX IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`) because the
  bootstrap script and the Flyway migration can both have created the objects.

### Partition / retention / quality

```bash
scripts/db/partition/create-partitions.sh   # next 3 months
scripts/db/partition/drop-old-partitions.sh  # 24-month retention
scripts/db/retention/apply-retention.sh      # audit 2y, login 1y, api logs 90d, notify 6mo, order events 3y
scripts/db/quality/check-quality.sh
```

`inv_reservation` lives in `db_inventory` and `sup_purchase_order` in
`db_supplier` — not `db_order`.

**The four scripts are now scheduled.** `deploy/maintenance/run-maintenance.sh`
only calls them (it never inlines SQL): the compose service `db-maintenance`
under the `maintenance` profile runs it in `loop` mode (monthly cycle
create + create-audit, weekly cycle drop + retention), and
`deploy/k8s/db-maintenance-cronjob.yml` ships two CronJobs — monthly `0 3 1 * *`
(`once all`) and weekly `0 3 * * 1` (`once drop` then `once retention`, both
always run, non-zero exit if either failed). The k8s ConfigMap
`db-maintenance-scripts` is a **copy** of the repo scripts — changing a script
means refreshing it. The runner's env names are the ones the scripts actually
read (`DB_HOST` / `DB_PORT` / `DB_USER` / `DB_PASSWORD`, plus `CH_*`), not the
`PG*` names. Runbook and VM verification checklist:
`docs/operations/OPERATIONS_MANUAL.md`.

## Frontend (`cognora-aura-web`)

Next.js 16.4 App Router / React 19 / TypeScript, `next-intl` for i18n.
**已拆分到独立仓库
[`cognora-aura-web`](https://github.com/dengxingzhi000/cognora-aura-web)**，
不在本仓库、也不在父 POM 中。下面保留技术约定，作为后端接口/契约的对照。

**Target stack (the migration is in progress):**

| Layer | Choice | Rule |
|-------|--------|------|
| Styling | Tailwind CSS v4 | No second CSS-in-JS layer |
| UI | shadcn/ui (`src/components/ui`) | Component code is vendored; edit the source |
| Server state | TanStack Query v5 | One `QueryClient` in the client `QueryProvider`; never wrap query data in `'use cache'` |
| Client state | Zustand | UI state only (sidebar, theme, filter context) — no server data |
| Forms | React Hook Form + Zod | Long forms use `zodResolver` + `FormField` |
| Tables | TanStack Table v9 by default; AG Grid on demand | AG Grid only through the lazy `DataGrid` wrapper |
| Charts | Recharts (KPI), ECharts (complex), G6 (topology) | All lazy; ECharts imports only `echarts/core` |
| Tests | Vitest + Playwright | Unit tests for data transforms; E2E for core ledger paths |

Ant Design 6 is still present on the non-migrated screens (dashboard and
product have been migrated first). Do not add new Ant Design screens; port
them to shadcn/ui incrementally. `src/lib/design-tokens.css` remains the
single palette source for Ant Design, Tailwind and canvas charts.

```bash
git clone https://github.com/dengxingzhi000/cognora-aura-web.git
cd cognora-aura-web
npm install
npm run dev          # http://localhost:3000
npm run lint         # `eslint .` — `next lint` was removed in Next 16
npm run typecheck    # TypeScript 7 (`@typescript/native`)
npm test             # Vitest (unit)
npm run test:coverage
npm run test:e2e     # Playwright
```

- Routes are locale-prefixed — `/{locale}/...` (`zh-CN`, `en-US`) — handled by
  `src/proxy.ts` (next-intl), which also redirects unauthenticated users
  to `/login` unless an `access_token` cookie is present. Next 16 renamed the
  `middleware.ts` convention to `proxy.ts` (the `middleware` export → `proxy`).
  `src/app/layout.tsx` owns `<html>`/`<body>`; `LocaleAttributes` sets
  `lang` inside `[locale]/layout.tsx` (never render a second `<html>`).
- Tailwind v4 is configured CSS-first: `postcss.config.mjs` +
  `src/app/globals.css` (`@theme inline` aliases the design tokens to shadcn
  variables; dark mode keys off `[data-theme="dark"]`). `components.json`
  lets `npx shadcn@latest add <component>` write directly into
  `src/components/ui/`.
- Lazy-loading is enforced by ESLint `no-restricted-imports`: bare `echarts`,
  `echarts-for-react`, `@antv/g6`, `ag-grid-community` and `ag-grid-react`
  are errors outside their wrappers (`src/components/charts`,
  `src/components/data-grid`, `src/lib/charts`). AG Grid CSS is imported
  statically in `src/app/layout.tsx`.
- Dashboard is a client-rendered page (`dashboard-client.tsx`) whose service
  aggregates real gateway data: orders (up to 5 x 200 rows), inventory stats,
  low/out-of-stock rows, the SKU catalog and the supplier page total. The old
  server-side `prefetchQuery` was removed because it could not forward the
  auth/tenant cookies to the gateway.
- Lint uses the **flat config** `eslint.config.mjs` (ESLint 10 dropped
  `.eslintrc`); `eslint-config-next@16` ships native flat-config arrays.
  `eslint-config-next/typescript` is deliberately not enabled — see the
  comment in `eslint.config.mjs`.
- TypeScript 7 and TypeScript 6 run side-by-side: `@typescript/native` aliases
  `typescript@7` and is the compiler behind `npm run typecheck`; `typescript`
  aliases `@typescript/typescript6` because `typescript-eslint` (bundled with
  `eslint-config-next@16`) still declares `typescript >=4.8.4 <6.1.0` and
  hard-fails on the TS 7 API. ESLint and Next's build-time check use the TS 6
  API; `npm run typecheck` is the TS 7 gate. Do not run `npx tsc` directly —
  npm's `.bin/tsc` may point at the TS 6 shim.
- API base URL: `NEXT_PUBLIC_API_BASE_URL`, consumed by
  `src/lib/api/client.ts`. Gateway routes strip their first segment: auth is
  `/platform-auth/api/auth/**` → `/api/auth/**`, system is `/platform-system/api/system/**` →
  `/api/system/**`. The local `.env.local` leaves the variable empty so axios
  calls the Next origin and the rewrites in `next.config.ts` proxy each
  `/<project>-<domain>/**` prefix to its `API_<SERVICE>_TARGET`. Point it at the
  gateway (`http://localhost:8761`) to bypass the rewrites. Supplier, purchase,
  warehouse, logistics, finance, notify and analytics have their own targets;
  the defaults are the ports in the Ports table.
- Feature code lives in `src/features/<domain>/`; pages in
  `src/app/[locale]/(app)/<domain>/`.
- See `cognora-aura-web`'s `README.md` for the stack contract and migration checklist.
- API clients: `src/lib/api/contracts/` holds backend DTOs and
  `src/lib/api/services/` holds gateway-aware auth/system calls;
  `src/lib/api/envelope.ts` unwraps `ApiResponse<T>`. System feature services
  map DTOs to UI models in `src/features/system/lib/mappers.ts`.
  `src/lib/api/generated/` holds openapi-generator output (regenerate, never
  hand-edit) and is excluded from ESLint. `orval.config.ts` exists but `orval`
  is not a dependency — that path is dead.
- **Fetching the OpenAPI docs**: every service publishes its document at
  `/api/public/v3/api-docs`, but the request **must carry an `X-Tenant-Id`
  header** — `TenantFilter` runs with `cognora.tenant.required=true` and rejects
  the request without tenant context (401/500). Swagger UI is disabled by
  default (`springdoc.swagger-ui.enabled=false`), so there is no HTML page —
  only the JSON.
  ```bash
  node scripts/api/fetch-openapi.mjs <host> --out docs/api   # 16 live services
  cd ../cognora-aura-web && npm run generate:api              # TS clients
  ```
  The fetch script normalises two things the deployed services get wrong: the
  security scheme is published as `"Bearer Authentication"` (the OpenAPI spec
  requires `^[a-zA-Z0-9.\-_]+$`, and openapi-generator rejects it), and the
  controller `@Tag` values are Chinese, which collapses every operation of a
  service into one `DefaultApi` class. Both are mapped to ASCII names.
  `openapitools.json` reads the checked-in JSON in `docs/api/`, not a live URL,
  so generation works offline; the key is `globalProperty` (singular) — the
  plural `globalProperties` makes the CLI abort with "Found unexpected
  parameters".
- Gateway path model: only `auth` / `system` / `common` have explicit routes
  (`StripPrefix=1`), everything else is reached through the Nacos discovery
  locator as `/<project>-<domain>/**`. So the frontend calls
  `/platform-auth/api/auth/**`, `/platform-system/api/system/**`,
  `/scm-order/api/v1/**`, `/platform-inventory/api/v1/**`,
  `/scm-supplier/api/v1/**`, `/scm-purchase/api/v1/**`,
  `/lms-tms/api/v1/**`, `/scm-warehouse/wms-*/**`,
  `/scm-finance/**`, `/platform-notify/**`, `/platform-approval/**`,
  `/platform-audit/**`, `/platform-tenant/**`, `/platform-document/api/v1/**`,
  `/platform-file/**` and `/ecom-analytics/api/v1/**`.
- The business screens are all wired to real gateway APIs now. Dashboard,
  finance, logistics, supplier, notification, purchase and warehouse no longer
  ship in-file mock arrays; their feature services map backend DTOs in
  `src/features/<domain>/lib/mappers.ts`. Tenant, approval and audit pages use
  the backend DTOs directly.
- **Backend gaps:** the one still open is platform-message, which publishes no
  OpenAPI document at all. The older gaps are closed: document/file gained the
  `/page` endpoints (see below) and scm-finance gained
  `GET /reconciliation-record/page` (keyword/period/status/hasDiff) plus the
  reconcile → confirm → mark-diff → reject transitions and
  `/accounting-period/page|current|closed|open|close` — don't treat
  `/finance/reconciliation` as ID-only any more.
- `scm-purchase` gained `/api/v1/pur-order/{page,{id},{id}/items}`; the header
  is a read-only projection of `pur_order`. `platform-notify` gained
  `sys_user_notification` (Flyway `V1__sys_user_notification.sql`) and
  `/sys-user-notification/{page,unread-count,{id}/read,read-all}` for the
  message center. `scm-finance` `/invoice/page` now accepts an optional
  `partyId` so the UI can list every invoice in the tenant.
- `scm-order` gained
  `GET /api/v1/orders/dashboard/summary?range=TODAY|LAST_7_DAYS|LAST_30_DAYS&compare=NONE|PREVIOUS_PERIOD|YEAR_OVER_YEAR`
  (`OrdOrderDashboardQueryService`). It aggregates revenue/orders per day
  (per hour for `TODAY`), status counts and the all-time backlog in
  PostgreSQL, so the dashboard no longer pages through orders in the browser;
  each trend point carries `startTime`/`endTime` for drill-down into
  `/order?startTime=&endTime=`. The order list reads `status`, `startTime` and
  `endTime` from the URL and mirrors filter changes back into it.
- **`ord_order.create_time` is `timestamptz`** (the deployed schema, not the
  `TIMESTAMP` in `scripts/db/microservices/012_db_order.sql`) while the Postgres
  session runs UTC and the containers run `TZ=Asia/Shanghai`. Binding a bare
  `LocalDateTime` lets the session zone pick the instant, so day/hour buckets
  and range filters shift by 8 hours. Use `com.cognora.scm.order.util.SqlTime`:
  bucket with `create_time at time zone <zone>` and filter with
  `create_time >= ({0}::timestamptz)` bound from `SqlTime.absolute(...)`;
  `OrdOrderDashboardQueryServiceTest` and `TenantInterceptorTest` pin this.
- Order and inventory do **not** return `PageResult`. `POST .../query` takes
  `pageNum`/`pageSize` (or `page`/`size` for inventory) in the body and returns
  the raw MyBatis-Plus `Page` echo (`records/total/size/current`), normalized by
  `contracts/page.ts`. `unwrap()` treats a missing `data` key as success because
  `ApiResponse` is `@JsonInclude(NON_NULL)`; the inventory reservation
  controller returns bare literals, not an envelope.
- scm-order exposes no fuzzy search (only exact `orderNo`/`userId`), never
  embeds line items, and has no `customerPhone`. platform-inventory serves alert,
  snapshot, movement-log and reservation-query APIs:
  `/api/v1/inventory/alerts/{query,stats,{id}/resolve,scan}`,
  `/api/v1/inventory/snapshots/{query,trend,generate}`,
  `POST /api/v1/inventory/logs/query` and
  `/api/v1/inventory/reservations/{query,{businessKey}}`.
- platform-document and platform-file gained the list endpoints their pages need:
  `/api/v1/templates/page`, `/api/v1/documents/page`,
  `/api/v1/document-files/page` and `/api/v1/files/page`.
- Business APIs are fail-closed without `platform-system`: `ApiAccessControlFilter`
  asks `PermissionService.findPermissionsByUrl`, whose HTTP client throws
  `AccessDeniedException` when the lookup fails. Start `platform-system` (or send a
  token whose permissions resolve) before expecting a 200.
- Playwright (`playwright.config.ts`) auto-starts `npm run dev` on :3000 and
  runs Chromium, Firefox and WebKit.

## Testing

- Unit tests are JUnit 5 + Mockito. The parent POM sets surefire
  `<excludedGroups>integration</excludedGroups>`, so every `@Tag("integration")`
  test (Seata AT/TCC, XXL-Job, order lifecycle, product search) is **skipped by
  default**. Those need Docker/Testcontainers; `AbstractIntegrationTest` (in
  `platform/common/core`) starts PostgreSQL, Redis and Kafka containers, but its
  `db/init-test.sql` init script does not exist in the repo.
- Testcontainers is on **2.x**: the module artifacts are
  `testcontainers` / `testcontainers-postgresql` / `testcontainers-kafka`, and
  the container classes moved to `org.testcontainers.postgresql.*` /
  `org.testcontainers.kafka.*` (the old `org.testcontainers.containers.*`
  names are deprecated shims).
- The POM's `<excludedGroups>` wins over `-DexcludedGroups=`, so re-enabling
  integration tests means editing the parent POM or adding a profile.
- **CI still does not boot business-service Spring contexts.** `build` runs Mockito
  units; the one exception is `platform-agent`'s `AgentServiceApplicationTest`, which
  boots the BFF with H2, discovery and the task center disabled.
  A `@ContextSmokeTest` mechanism (real `@SpringBootApplication` + in-memory H2)
  was written and then **withdrawn**, because the contexts it booted for
  `ecom-payment` and `ecom-order-center` could not start: those services need
  wiring that the exclusion list did not cover, so the job was red for reasons
  unrelated to the change under test. The H2 driver and `dubbo-registry-multicast`
  stay on the test classpath (parent POM) and `@ContextSmokeTest` is the design
  recorded in `docs/development/COVERAGE_GATE.md`; re-introduce it only together
  with a context that actually starts.
  The defect class it was meant to catch is real and still uncovered: CI never
  constructs beans, so a missing `@Service`, an ambiguous bean or an unsatisfied
  dependency ships silently. When you touch wiring, boot the service locally.
  `scm-order` is the hardest case: it needs PostgreSQL, Redis, RabbitMQ (the
  `RabbitAdmin` declares queues at startup), a Nacos registry (Dubbo consumers
  such as `InventoryDubboService`) and a reachable XXL-Job admin
  (`XxlJobConfig` refuses an empty `xxl.job.admin.addresses`). It also needs
  `spring.datasource.dynamic.datasource.master.*` — `dynamic-datasource` is on
  the classpath of every service, and MyBatis fails with
  "Property 'sqlSessionFactory' or 'sqlSessionTemplate' are required" when the
  primary datasource is missing.
- Two `platform/common` idioms caused most of those failures and should not be
  reintroduced: `@ConditionalOnMissingBean` on a `@Component`/`@Service`
  self-excludes (the condition sees the bean being registered) — put the
  fallback in an `@AutoConfiguration` listed in
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`;
  and `@ConditionalOnBean(...)` inside a component-scanned `@Configuration`
  evaluates before auto-configuration, so it is always false for
  auto-configured types.
- CI runs `mvn clean test-compile test` on PRs and `mvn clean verify` on
  pushes.
- **Coverage is gated by a ratchet, not a single threshold.**
  `jacoco.skip=true` is still the default, so a plain `mvn verify` does NOT run
  the coverage rules. The `coverage-gate` CI job passes
  `-Djacoco.skip=false` plus `-Djacoco.line.minimum` / `-Djacoco.branch.minimum`
  per module, reading them from `scripts/ci/coverage-baseline.tsv`. Measured
  2026-11-14: gateway 71.8%/54.9%, payment 62.4%/57.6%, order-center 39.1%/39.3%,
  common-web 20.8%/17.7% — a flat 70/60 gate would be red forever and then get
  switched off again. Note the last two are *lower* than an earlier reading
  because the context-smoke tests were withdrawn (see above): booting a Spring
  context executed a lot of wiring code, and its coverage left with it. The
  numbers are the real水位, not the goal. **A module's numbers may only go up**:
  add tests, then raise that row; a deliberate test/code removal is the only
  reason to lower one, recorded in the TSV. Modules absent from the TSV are not
  gated yet. The `coverage-gate` job installs the root aggregator POM and uses
  `-am` for the gated modules' dependencies — without both, every `-pl` run
  fails to resolve a reactor sibling before any test executes.
  See `docs/development/COVERAGE_GATE.md`.

### 端口冲突与覆盖率相关脚本

`python3 scripts/ci/check_port_conflicts.py` fails the build when two services
declare the same `server.port` or two compose services publish the same host
port. It runs in the `build` job. **Ports already resolved** (do not re-add the
old numbers): `platform-message` is **8215** (approval keeps 8209);
`schema-registry` publishes host **18081** (container 8081, for
`platform-system`); Grafana publishes host **13000** (container 3000, for the
Next.js dev server); `alertmanager` publishes host **9094** (container 9093, for
Kafka). Each was previously the second process to start losing the bind.


## Kubernetes

`deploy/k8s/` holds overlapping manifest styles — **the same service often has
both**, so one glob does not cover everything. File prefixes follow the Spring
service names (`platform-*.yaml` for the platform modules, `scm-*.yaml` for
order/warehouse/finance/supplier/purchase, `lms-tms*` for logistics):

- Single-file `<svc>.yaml` (Deployment + Service in one file) for 17 services:
  platform approval, audit, auth, file, gateway, inventory, message, notify,
  product, system, tenant — scm finance, order, purchase, supplier, warehouse —
  and lms-tms.
- Split `<svc>-deployment.yml` + `<svc>-service.yml` for 14: platform auth
  (plus a `platform-auth-canary` pair and `platform-auth-hpa.yml`), agent,
  document, gateway, inventory, product, system — enterprise-agent,
  browser-agent — scm finance, purchase, supplier,
  warehouse — and lms-tms (which also has the single-file style).
  `browser-agent-pvc.yml` backs its screenshot/artifact volume.
- Shared: `_helpers.tpl`, `configmap.yml`, `namespace.yml`, `secrets.yml`,
  `multi-az-topology-spread.yaml`.

Helm charts live in `deploy/helm/cognora-aura-platform`, ArgoCD in
`deploy/argocd`. Health endpoint: `/actuator/health` on each service's port.

**The e-commerce manifests exist now, but they are generated — do not hand-edit.**
The 8 `deploy/k8s/ecom-*.yaml` files come from
`scripts/gen_ecom_k8s_manifests.py`, which derives each service's port, database
and extra env from its own `application.yml` and cross-checks them against a
table in the script. Regenerate instead of editing:

```bash
python3 scripts/gen_ecom_k8s_manifests.py          # rewrite the manifests
python3 scripts/gen_ecom_k8s_manifests.py --check  # CI: table vs code, and stale files
```

Why a generator: the 8 files are ~90 near-identical lines each, and a wrong
database name or a missing secret is invisible until a pod fails to start. The
script fails instead of emitting a wrong manifest — verified by both drift modes
(corrupt a manifest; put a wrong database in the table). `--check` runs in the
`build` job. The ecom layer **shares** databases
(`ecom-member`→`db_user`, `ecom-payment`→`db_finance`,
`ecom-mall`/`ecom-order-center`→`db_order`, `ecom-fulfillment`→`db_warehouse`,
`ecom-promotion`→`db_promotion`, `ecom-analytics`→`db_analytics`), which is
exactly why the name cannot be derived from the service name and is pinned in
that table. `ecom-search` has **no** relational datasource — Elasticsearch only.

These manifests are generated from the existing pattern and have **not** been
deployed to a real cluster; treat them as a starting point, not proof of
deployability.

## CI

`.github/workflows/maven-build.yml` — on push/PR to `master`/`develop`:

- **PR**: `mvn clean test-compile test` — unit-test failures fail the job. 前端
  已拆分到 `cognora-aura-web`，其 typecheck/lint/test/build 在该仓库的 CI 中执行，
  不再占用本仓库的 **Build and Test**。
- **Push**: `mvn clean verify` + Codecov upload. `verify` still skips JaCoCo
  (the parent sets `jacoco.skip=true`), so the coverage gates never run in CI.
- **Push only**: the databases are initialised and
  `scripts/db/ci_validate_tenant_id.sql` runs against **14** databases
  (`db_user`, `db_org`, `db_permission`, `db_product`, `db_inventory`,
  `db_order`, `db_warehouse`, `db_logistics`, `db_supplier`, `db_purchase`,
  `db_finance`, `db_audit`, `db_notify`, `db_approval`). The SQL file expects
  46 tables to carry `tenant_id` (including `sys_audit_log` and
  `sys_sensitive_operation_log`); `db_document` and `db_analytics` are **not**
  in the CI loop even though the SQL lists `doc_*` tables.
- **The build job also validates the OpenAPI snapshots — on PRs, not just
  pushes**: `python3 scripts/ci/check_openapi_drift.py` ("Validate OpenAPI
  snapshot against controller mappings") fails when the `(HTTP method, path)`
  request mappings of the `lms-tms` or `platform-inventory` controllers no
  longer line up with `docs/api/openapi-scm-logistics.json` /
  `openapi-scm-inventory.json`. Touch those controllers ⇒ update the snapshot
  in the same PR. Other services pin contract fragments in unit tests instead
  (e.g. `FinanceOpenApiCurrencyContractTest`, `AuditControllerContractTest`).
- **Second tenant-scope validation (push only)**: `migrations/007` +
  `008` are applied to `db_permission` and
  `scripts/db/ci_validate_tenant_admin_scope.sql` asserts `ROLE_TENANT_ADMIN`
  holds no `tenant:*` permission and no `menu:tenant%` console shortcut is
  granted to non-platform roles.
- **Docker images are built for 16 services** by the branch workflow:
  platform auth/gateway/system/product/inventory/agent/approval/audit/notify/tenant,
  scm order/warehouse/supplier/finance/purchase and lms-tms. The independent
  enterprise-agent and browser-agent repositories own their runtime images.
  Deploy jobs still roll only auth, gateway and system images
  (dev from `develop`, prod from `master`).

Other workflows: `codeql.yml`, `backup.yml` (daily 02:00 DB backup),
`release-docker.yml`, `deploy-gh-pages.yml`, `stale.yml`, `labeler.yml`.
`maven-build.yml` also has three jobs beyond `build`: `code-quality`
(SonarCloud, only when `SONAR_ORG` is set), `security-scan` (OWASP dependency
check, `continue-on-error`), and `docker-build` → `deploy-dev`/`deploy-prod`.

**Releases are tag-driven and there is no changelog file.** GitHub Releases are
the single source of truth; their notes are generated from PR labels
(`.github/release.yml`, fed by `.github/labeler.yml`). Never edit a version by
hand: `scripts/release/cut-release.ps1|sh` bumps every module with
versions-maven-plugin, commits, tags and pushes. `release-docker.yml` then
refuses to build unless the tag is on `master`, `maven-build.yml` is green for
that commit, and every `pom.xml` declares the tag version
(`scripts/ci/check_release_version.py`). Images are pushed to GHCR with an SBOM
and a build-provenance attestation, and the release carries
`release-manifest.txt` with every image digest. `deploy-prod` runs behind the
`production` environment (required reviewers) and a `production-deploy`
concurrency lock.

## What not to do

- No `javax.servlet` — use `jakarta.servlet` (enforced by maven-enforcer).
- No cross-database logic outside `service/query/` + `service/command/`.
- No PostgreSQL inventory queries in hot paths — Redis + Lua only.
- No UNIQUE constraint on a partitioned table without the partition key.
- Do not start business services before Gateway + Auth + System.
- Do not use `org.springframework.kafka.support.serializer.JsonSerializer` /
  `JsonDeserializer` / `JsonSerde` — removed in Spring Kafka 4.0; use
  `JacksonJsonSerializer` / `JacksonJsonDeserializer` (`platform/common/integration`).
- Do not add schema changes to `scripts/db/microservices/` for a service that
  has Flyway migrations — use `db/migration/V<n>__*.sql`; for services without
  a Flyway dir (finance, audit, lms-tms) use
  `scripts/db/migrations/<svc>_NNN_<topic>.sql`.
- Do not rename `com.cognora.*` packages or the `cognora.*` config prefixes
  without a repo-wide sweep.
- Do not reintroduce a hand-written `CHANGELOG.md`, and do not edit module
  versions by hand — use `scripts/release/cut-release.ps1|sh`.
- Do not put the permission list back into the access token
  (`JwtUtilsTokenSizeTest` fails past 4KB), and do not let a permission-lookup
  failure continue as "roles only" — see
  `docs/security/PERMISSION_RESOLUTION_CONTRACT.md`.
- Do not authorise a service-to-service endpoint by adding it to
  `exempt-paths`; add it to `internal-signature-paths` so the HMAC is required.
- Do not try to "repair" the mojibake in Chinese comments/strings — 194 files
  carry unrecoverable UTF-8 corruption (`docs/mojibake-report.md` lists them,
  regenerated 2026-12-14 against the current `com.cognora` paths).
  Leave those lines alone unless you are rewriting the comment anyway.

## Where to read more

- `docs/README.md` — reading order (Chinese).
- `docs/design/ARCHITECTURE.md`, `docs/design/CQRS_ARCHITECTURE.md`,
  `docs/design/ADR.md`
- `docs/development/DEVELOPMENT_STANDARDS.md` — coding, config, API conventions
- `docs/multi-tenant/MULTI_TENANT_GUIDE.md`
- `docs/technical/API_DESIGN.md`, `docs/technical/DATABASE_DESIGN.md`
- `docs/operations/OPERATIONS_MANUAL.md` + `docs/operations/runbooks/`
- `README.md` — setup and architecture (accurate);
  `QUICK_START.md` is Chinese and partly stale (it omits
  `-f com.scm.parent/pom.xml`).

Agent skills are **not** vendored in this repo — there is no `.opencode/`
directory. The `skill` tool loads skills from the user's global OpenCode
config; there is no in-repo plugin system.
