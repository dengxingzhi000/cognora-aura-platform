# AGENTS.md

Working notes for AI agents. Verified against code/config on 2026-12-28; if this file conflicts with code, trust the code
and fix this file in the same change. Java 25 / Spring Boot 4 monorepo; the Next.js frontend (`cognora-aura-web`) and the
two agent runtimes (`enterprise-agent`, `browser-agent-spike`) live in separate repositories.

## Build

**No root `pom.xml`:** every Maven command needs `-f com.scm.parent/pom.xml`; aggregators live under `../platform`,
`../scm`, `../ecom`, `../lms`.

```bash
mvn install -f bom/pom.xml                               # internal BOM once per clone
mvn clean install -f com.scm.parent/pom.xml              # full build
mvn clean install -DskipTests -f com.scm.parent/pom.xml  # fast build
mvn test -pl ../scm/order/service -f com.scm.parent/pom.xml
mvn test -pl ../scm/order/service -Dtest=OrderServiceTest -f com.scm.parent/pom.xml
mvn verify -Djacoco.skip=false -f com.scm.parent/pom.xml # CI passes TSV thresholds
```

- `-pl` is relative to `com.scm.parent/` (`-pl ../scm/order/service`; `-pl scm/order/service` fails). Fresh clone: install `bom/pom.xml` first; `cognora-bom`
  and `platform/common/*` aren't in `~/.m2` — use `-am` or full `install`. CI also runs `mvn install -N -DskipTests -f com.scm.parent/pom.xml` before `-pl`
  because Maven fetches parent POMs from the repo, not the reactor.
- Toolchain: `java` is JDK 25 (GraalVM/Temurin); `mvn` is **not on PATH**. `build.bat`/`mvnw.bat` select a JDK 25 from `%USERPROFILE%\.jdks`
  (`graalvm-jdk-25*`, `temurin-25*`, `jdk-25*`) or fall back to `JAVA_HOME` (they fail fast when it is not 25), and hard-code the Maven 3.10.3 under
  `~/.m2/wrapper/dists/apache-maven-3.10.3-bin/apache-maven-3.10.3`; call that `mvn.cmd` directly or put Maven 3.10.x on `PATH`. Maven 3.10.x raises
  POM validation to errors (duplicate plugins/dependencies, malformed coordinates) — fix the POM instead of passing `-Dmaven.resolver.validation=off`.
- **Baseline:** Java 25, Spring Boot **4.2.1**, Spring Cloud **2026.0.1**, Spring Cloud Alibaba **2025.1.0.0** (SCA is the Boot 4.2 ceiling — check SCA before
  bumping). JDK 25 idioms in use: `ScopedValue` for request-scoped immutable context (see `AuthTokenContext`; do not add new `ThreadLocal` request context),
  flexible constructor bodies (validate before `this(...)`/`super(...)`), Stream Gatherers (`Gatherers.windowFixed`), unnamed variables `_`. Preview features
  (primitive patterns, structured concurrency, stable values) are not enabled — do not use them. JSON is **Jackson 3 only**: `tools.jackson.databind.*`; `@JsonSerialize`/`@JsonDeserialize` from `tools.jackson.databind.annotation`; only core
  annotations stay in `com.fasterxml.jackson.annotation` (plus JJWT's Jackson 2 runtime). Never add `com.fasterxml.jackson.databind`: Boot 4's Jackson 3
  `JsonMapper` silently ignores Jackson 2 databind annotations (snowflake IDs stop being strings, `@Sensitive` stops masking).
- **Pinned:** `mybatis-plus-spring-boot4-starter` 3.5.19, `dynamic-datasource-spring-boot4-starter` 4.6.0, Dubbo 3.3.7, Seata `org.apache.seata:*` 2.5.0 (no
  `io.seata.*` shim; TCC uses `org.apache.seata.rm.tcc.*`), Sentinel 1.8.9 + `sentinel-spring-webmvc-v6x-adapter`
  (`...spring.webmvc_v6x.callback.BlockExceptionHandler`, 4-arg), Flyway 13.15.0, PostgreSQL 42.7.15, springdoc 3.3.0, webauthn4j 0.32.1, Testcontainers 2.0.5.
- Boot 4.2 `spring-boot-starter-amqp` lacks classic `spring-rabbit`; `platform/common/integration` declares it for `RabbitTemplate`/`@RabbitListener`. Kafka 4
  removed `JsonSerializer`/`JsonDeserializer`/`JsonSerde`; use `JacksonJsonSerializer`/`JacksonJsonDeserializer`.
- **`spring-boot-maven-plugin` is skipped by default** in the parent POM. Deployables override `<skip>false</skip>` — without it `spring-boot:run` exits 0
  without starting and `package` emits a plain jar that breaks `Dockerfile COPY service/target/*.jar`. `platform-audit`/`platform-inventory` repackage over the
  installed artifact, so they use `<classifier>exec</classifier>` and Dockerfiles copy `*-exec.jar` (keep it); other Dockerfiles copy `*.jar`.
- Forbidden: `javax.servlet` (use `jakarta.servlet`), `mybatis-plus-spring-boot3-starter`, `dynamic-datasource-spring-boot3-starter`, `io.seata.*`,
  `sentinel-spring-webmvc-6x-adapter`.

## Layout & search traps

- **Reactors:** `platform/` (common + gateway/auth/system/tenant/audit/notify/file/document/message/approval/product/inventory); `scm/`
  (order/warehouse/purchase/supplier/finance); `ecom/` (member/promotion/payment/order-center/mall/search/fulfillment/analytics/live); `lms/` (tms). Most split
  `api/` (Dubbo) + `service/` (Boot app); `platform/auth|gateway|agent` and `ecom/live` are flat. `platform/common/`: `core`, `data`, `data-rw`, `data-rw-stub`,
  `cache`, `web`, `system-contract`, `monitoring`, `integration`, `decision-matrix`, `decision-engine`, `security/{core,api}`.
- `com.cognora.*` packages (`com.frog` renamed), but Spring config prefixes stay **`cognora.*`** (`cognora.security.*`, `cognora.mybatis`, ...); new YAML uses
  `cognora.*`. Never rename packages/prefixes without a repo-wide sweep.
- **Exclude from searches/globs:** `cognora-aura-web/` (Next.js, separate repo), `enterprise-agent/` (Python/FastAPI nested repo), `browser-agent-spike/`
  (Node/Playwright nested repo), `target/`, `node_modules/`, `.git/`, `.wt-sys-master/` if it reappears. `scripts/rename-packages.ps1` is a historical one-off.
  Don't "repair" mojibake in Chinese comments/strings — 194 files have unrecoverable corruption (`docs/mojibake-report.md`, 2026-12-14, current `com.cognora`
  paths); leave lines alone unless rewriting them.

## Runtime, ports, compose

- **Start order:** infra → Gateway (8761) → Auth (8106) → System (8081) → business services. Without healthy Nacos a service cannot register; without
  `platform-system` it cannot resolve permission lookups over Dubbo.
- **Ports** (from `application.yml`; `python scripts/ci/check_port_conflicts.py` enforces): Gateway 8761, Auth 8106, System 8081, Product 8201, Inventory 8202,
  Order 8203, Warehouse 8204, Logistics (`lms-tms`) 8205, Supplier 8206, Purchase 8207, Finance 8208, Approval 8209, Audit 8210, Notify 8211, Tenant 8212,
  Document 8213, File 8214, Message 8215, Agent BFF 8217, Mall 8301, Member 8302, Promotion 8303, Payment 8304, Order-Center 8305, Fulfillment 8306, Search
  8307, Analytics 8308, Live 8309.
- Resolved collisions — do not re-add: `platform-message` 8215 (approval 8209), `schema-registry` host 18081/container 8081 (for `platform-system`), Grafana
  13000/3000 (Next dev), `alertmanager` 9094/9093 (Kafka). Redis is deliberately not host-exposed in `docker-compose.yml` (6379 on the deploy VM is another
  project); use the `scm-network` alias; other infra ports live in `docker-compose.yml`.
- **Compose profiles:** default = 25 infra containers; `core` = 18 core services; `ecommerce` = 9 ecom services incl `ecom-live`; `agent` = `enterprise-agent`
  (8762), `browser-agent` (4320), `platform-agent` (8217); `maintenance` = `db-maintenance`.
- **Deployment VM:** `192.168.0.121`, user `root`; password in password manager entry `cognora-aura-platform / prod-vm` — never write it in the repo. Deploy
  from there with `docker compose --profile core|ecommerce|... up -d --build`.
- **Secrets:** compose reads `POSTGRES_USER`, `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `RABBITMQ_PASSWORD`, `XXLJOB_MYSQL_PASSWORD`, `GRAFANA_PASSWORD`,
  `NACOS_AUTH_*` from env/`.env` beside the compose file. Ecom containers get `DB_HOST`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `NACOS_SERVER`; core
  services read Spring placeholders (`${DB_PASSWORD:...}`, `${API_SECRET_WEB_APP:}`, `${IDENTITY_SIGNATURE_SECRET:}`, ...; full list in `.env.example`). Never
  commit `.env`.
- **Agent integration:** `platform-agent` (8217) is the only public Java entry point; gateway strips `/platform-agent`, BFF exposes `/api/v1/agent/**`,
  `enterprise-agent`/`browser-agent` stay private. All share `API_SECRET_INTERNAL_SERVICE` (>=32 chars). Runtime calls use HMAC-SHA256-V3 over method, path,
  sorted query, body hash, trusted tenant/user/role, platform-token hash, device id, idempotency key. Only enterprise calls get the user's platform JWT/device
  headers; SCM tools use that delegated identity and never fall back to the shared account. `platform-agent` owns `platform_agent_task` in `db_agent`
  (`flyway_history_agent`); seed `scripts/db/seed/035_agent_permissions.sql`; runtime schemas `db_agent`/`db_browser_agent` live in separate repos; UI route
  `/{locale}/platform-agent` is in the web repo.

## Multi-tenant isolation (`platform/common/core`)

- `TenantFilter` (`OncePerRequestFilter`, `HIGHEST_PRECEDENCE + 10`) reads tenant UUID from `X-Tenant-Id`, `Tenant-Id`, or `tenantId` query param into
  `TenantContextHolder`; `cognora.tenant.required=true` (default) throws `TenantParseException` when missing; context cleared in `finally`.
- `TenantContextHolder` is `ThreadLocal<UUID>`; prefer `getRequiredTenantId()` (`getTenantId()` returns `null` silently). `AsyncTenantAutoConfiguration`
  publishes `tenantAwareTaskExecutor`; other executors lose context — wrap work in `TenantContextHolder.executeInTenantContext(...)`.
- `TenantInterceptor` (MyBatis; registered by `TenantMybatisAutoConfiguration` via `AutoConfiguration.imports`; disable with
  `cognora.tenant.sql-isolation=false`) appends `<from-alias>.tenant_id = '<uuid>'` to SELECT/UPDATE/DELETE. **Plugin ordering is load-bearing:**
  `MybatisPlusConfig.mybatisPlusInterceptor` is `@Order(0)`, tenant plugin `@Order(LOWEST_PRECEDENCE)`; tenant must stay outermost or pagination `*_mpCount` SQL
  loses the predicate.
- Skips statements without a FROM table; only the driving table of a JOIN is filtered (logs a warning); FROM subqueries aren't filtered. INSERT isn't rewritten
  — `AuditMetaObjectHandler` fills `tenantId`. Skipped tables = tenant registry + framework tables (`undo_log`, `flyway_schema_history`, `qrtz_*`, `xxl_job_*`,
  `act_*`, `flw_*`); extend via `cognora.tenant.exclude-tables` (trailing `*` prefix match).
- Both `db_audit` log tables are filtered and need `tenant_id` via Track A (`028_add_tenant_id_columns.sql`, also applied to `db_audit` by
  `init-all-databases.sh`) and Track B (inline in `005_db_audit.sql`); entities declare `fill = FieldFill.INSERT` `TenantId`. Existing `db_audit` without Track
  A fails: `column "tenant_id" does not exist`.
- `TenantProperties` is constructor-bound: keep `@ConstructorBinding` on the canonical constructor (an extra convenience constructor without it fails startup:
  "No default constructor found"). Record defaults: `failOnParseError=true`, `required=true`, `excludePaths=/actuator/**,/v3/api-docs/**`; no service overrides.
- `AuditMetaObjectHandler` fills only declared fields (`tenantId`, `createTime`, `updateTime`, `createBy`, `updateBy`, `deleted` optional — append-only/join
  tables rely on that); handles `TenantId`, `String`, `UUID`.

## Security: permissions, secrets, audit

- **Permissions resolve per request, not in tokens.** Tokens carry no permission list (hundreds of codes ≈26KB, past the ~4KB cookie limit).
  `JwtAuthenticationFilter` calls `PermissionService.findAllPermissionsByUserId` and stores it in request attribute `cognora.security.permissions-resolved`;
  `ApiAccessControlFilter` reuses it (`security.access.permissions.reused`). Legacy `permissions`-claim tokens aren't marked resolved, so checks still query
  authoritatively. Never put permissions back in tokens (`JwtUtilsTokenSizeTest` fails past 4KB).
- **Lookup failure is fail-closed:** permission-protected routes return `503 PERMISSION_SERVICE_UNAVAILABLE` when the permission service is down (not 403, not
  "roles only"). Only explicitly permission-free routes (`whitelist`/`exemptPaths`/signed internal channels: logout, session self-service, change-password,
  payment callbacks) proceed. Contract: `docs/security/PERMISSION_RESOLUTION_CONTRACT.md`.
- **Startup secret guard:** `StartupSecretValidator` (`platform/common/web`) and gateway's `SecurityConfigurationValidator` fail startup on placeholder/short
  secrets in production-like profiles (`prod*`, `prod`, `staging`, `uat`, `kubernetes`, `k8s`): `jwt.secret` placeholder or <64 bytes. Elsewhere only the dev
  default in `application.yaml` is allowed (WARN); k8s-manifest/`.env.example` values are still rejected. `cognora.security.secrets.strict` overrides; k8s and
  compose ecom inject `JWT_SECRET`/`API_SECRET_INTERNAL_SERVICE`.
- **Internal signing secret:** `InternalSignatureSecretResolver` resolves `security.signature.app-secrets.internal-service` → env `API_SECRET_INTERNAL_SERVICE`
  → `security.feign.secret-key` → `API_SECRET_INTERNAL_SECRET` (first non-blank). Signer `RestClientRequestSignatureInterceptor` and verifier
  `AuditWriteRequestGuard` share it. `AuditWriteSecurityValidator` refuses startup on blank/placeholder secret (`changeme` in k8s is rejected on purpose). Use
  the same random >=32-char `API_SECRET_INTERNAL_SERVICE` on every audit-reporting service. Service-to-service endpoints go in `internal-signature-paths` (HMAC
  required), never `exempt-paths`.
- **Audit trail:** `@AuditLog` (`platform/common/web`) is intercepted by `SysAuditLogAspect`, registered by `AuditLogAutoConfiguration` (not component scanning;
  also applies to `platform-auth`). Except platform-audit, services deliver via `SysAuditServiceClient` `POST /sys-audit-log` to Nacos service id
  `platform-audit` (`COGNORA_AUDIT_SERVICE_ID`; `scm-audit` only for older deployments); its interceptor forwards `X-Tenant-Id` + caller JWT so rows land in the
  caller's tenant; platform-audit persists directly.
- **Audit log is append-only; no HTTP delete route.** `POST /sys-audit-log` requires `AuditWriteRequestGuard` HMAC: headers
  `X-Timestamp`/`X-Nonce`/`X-Signature`/`X-App-Id`, HMAC-SHA256 over timestamp+nonce+appId+uri+sorted query params, 5-min skew, 403 via
  `SecurityErrorResponseWriter` if unsigned. Guard normalises paths first (strip matrix params, percent-decode, drop trailing slash) because Spring matches the
  parsed path. `POST /sys-sensitive-operation-log` is gone; only producer is `SysAuditLogServiceImpl.recordSensitiveOperation`.
- **Audit delivery is best-effort:** `RemoteSysAuditLogService` and the aspect swallow failures, so a committed high-risk operation can lack a row if
  platform-audit is unreachable (login/logout audits have no/revoked token). A connection-level failure retries once after ~150ms reusing the same `nonce`
  (idempotent via unique partial index `(tenant_id, request_nonce, create_time) WHERE request_nonce IS NOT NULL`,
  `scripts/db/migrations/audit_004_audit_log_request_nonce.sql`); timeouts aren't retried. Fail-closed pre-write/outbox remains an open decision.
- **Audit metrics:** `security.audit.delivery.failed` (callers/swallowed failures) and `security.audit.write.rejected` (platform-audit, ERROR with caller
  id/remote address); non-zero = auditing stopped on that path.
- `riskLevel >= 3` (password reset, role/permission grant, delete, lock, force logout) is mirrored to `sys_sensitive_operation_log` by
  `SysAuditLogServiceImpl.record()` (no other producer); skip mirror without `userId` (`user_id` NOT NULL), never lose the general row.
  `SysSensitiveOperationLog.realName`/`.deptName` are `@TableField(exist = false)` (`db_audit` lacks those columns).
- **Endpoint annotations:** write endpoints across domains carry `@AuditLog`. Exemptions are in `ApiAccessControlProperties` (`whitelist`, `exemptPaths`,
  `exemptPathExclusions`, `internalSignaturePaths`, `signatureOrPermissionPaths`). Exempt endpoints get **neither `@AuditLog` nor `@PreAuthorize`** (breaks
  service callers/callbacks/search indexing); endpoints with no permission-catalog row deliberately get no `@PreAuthorize` (listed in
  `docs/superpowers/specs/2026-11-12-permission-catalog-gaps.md`, denied as `API_NOT_REGISTERED`). `python scripts/ci/check_permission_annotation_drift.py`
  catches drift/exempt annotations.
- **Adding/renaming controllers:** add permission seed rows — one code per `(api_path, http_method)`, unique names per path, `hasAnyAuthority` only for genuine
  overlaps; run `python scripts/tools/permission_annotation_map.py` to update `docs/superpowers/specs/2026-11-12-permission-mapping.json`.

### E-commerce / live permission rules

- Exempt in `ApiAccessControlProperties`: `/api/v1/mall/cart/**`, `/api/v1/mall/reviews/**`, `/api/v1/members/**`, `/api/v1/promotions/**`,
  `/api/v1/payments/*`, `/api/v1/search/products/**` — **no `@PreAuthorize` there**. Promotion admin (`/coupon-templates/**`, `/flash-sales/page|{id}`) and
  `CouponController` keep `@AuditLog` only. Payment channel config/reconciliation live at `/api/v1/payment-channels` and `/api/v1/payment-reconciliations`, not
  `/api/v1/payments` (avoids `/payments/{id}/status` vs `/payments/channels/{id}` collision).
- Permission seeds: `scripts/db/seed/036_ecom_admin_permissions.sql`; batch 2 (seller page, admin favourites/history `/api/v1/mall/member-activity/**`, order
  items) is `scripts/db/seed/043_ecom_admin_permissions_batch2.sql`. `hasAnyAuthority` is mandatory for `/api/v1/mall/sellers/page` vs
  `/api/v1/mall/sellers/{sellerId}` and `ecom-order-center` `/api/v1/orders/{orderNo}/items` vs `scm-order` `/api/v1/orders/{id}/items` (same URL after gateway
  strip). Buyer favourites/history stay login-only self-scoped; admin cross-user reads `/api/v1/mall/member-activity/{favorites,history}/page` carry
  `@PreAuthorize`.
- **Live** (`ecom/live`, flat, 8309, `db_order`, `flyway_history_live`) uses prefix `/ecom-live/api/v1/live` — not `scm-*` aliases (gateway switch defaults
  off). Browser-direct gateway access needs `/ecom-live/**` in `security.signature.whitelist`; not in `mall-allowed-paths`. Live PKs are 18-digit snowflakes
  beyond JS safe integer; entities use `@JsonSerialize(using = ToStringSerializer.class)`, API contract IDs are always strings — never round-trip via
  `Number()`.
- Fulfilment routing `conditions_json` evaluates `all`/`any` groups with `eq/ne/gt/gte/lt/lte/in/nin/contains/exists`; a missing context field never matches
  (empty context only hits condition-less rules).

## Payments, order state, error responses

- **Exactly one verified way to mark a payment paid:** `PaymentCallbackVerifier` checks channel signature (Alipay RSA2; WeChat RSA2 + AES-256-GCM resource),
  merchant identity, 5-min replay window on callback timestamp. Only `PaymentOrderServiceImpl.handleVerifiedPaymentCallback` may call `applyPaid`, matching
  channel *and* amount against the stored order; Dubbo API deliberately has no callback method (no gateway in front of Dubbo). Amounts normalise to `BigDecimal`
  scale 2; >2 decimals rejected, not rounded; ceiling `PaymentAmount.MAX_AMOUNT` (`99999999.99`).
- **Order-center "paid" has one path:** `POST /api/v1/orders/{orderNo}/pay` only accepts service HMAC (`internalSignaturePaths`) and requires `paidAmount`
  (equal to order `payableAmount`) + `transactionId`; the old amount/transaction-less call is gone (`OrderCenterPaymentContractTest`). Caller `ecom-payment`'s
  `SignedOrderPaidNotifier` is triggered by `PaymentPaidListener` via `@TransactionalEventListener(AFTER_COMMIT)` (rolled-back local tx cannot advance order)
  over a signed `@LoadBalanced RestClient`; live tips (`LIVETIP-`) use `SignedLiveTipPaidNotifier`. Failure logs
  `ORDER_PAID_NOT_DELIVERED`/`LIVE_TIP_PAID_NOT_DELIVERED` + ERROR, doesn't fail payment (money received); reconciliation compensates. Pinned by
  `OrderPaidNotificationContractTest` and `OrderCenterPaymentContractTest`.
- **Order status:** enum state machine in `scm/order/service/.../domain/entity/OrderStatus.java` (`canTransitionTo()`/`validNextStatuses()`), enforced by
  `OrdOrder.transitionTo()` (Spring State Machine declared but unused). `PENDING_PAYMENT → PAID → PENDING_SHIP → SHIPPED → IN_TRANSIT → DELIVERED → COMPLETED`;
  `CANCELLED` only from `PENDING_PAYMENT`/`PAID`; `REFUNDING` from `PAID`..`DELIVERED`; `COMPLETED`/`CANCELLED`/`REFUNDED` terminal. Other entity types use
  `StatusValidator` (`platform/common/web`) → Dubbo `StatusMachineDubboService` in `platform-system`.
- **Error responses:** two `@RestControllerAdvice` beans are scanned by every service; Spring picks advice **per bean, not per method** (first ordered bean with
  any applicable handler wins). Keep `SecurityRestExceptionHandler` (`platform/common/web`, `HIGHEST_PRECEDENCE + 10`) limited to `AuthenticationException` (SPA
  parses text for 2FA), `AccessDeniedException`, validation — **never an `Exception` catch-all**, which shadows `GlobalExceptionHandler`
  (`platform/common/core`), turns business exceptions into 500s and leaks raw `e.getMessage()` (`Handler dispatch failed: ...`). `GlobalExceptionHandler` owns
  the catch-all, resolves status from `ErrorResponse`/`@ResponseStatus` (404/405 stay 4xx), logs stack + traceId, returns generic text + `X-Request-ID` for 5xx.
  Only app-authored `ServiceException`/`BusinessException` messages may reach clients; never build one as `"…: " + e.getMessage()`. Filter-chain failures bypass
  advice — write via `SecurityErrorResponseWriter` like `JwtAuthenticationFilter`.

## Datasources, read-write separation, CQRS

- **`@DS` (platform-system only):** `@DS("user"|"org"|"permission"|"approval"|"audit"|"notify")` (baomidou dynamic-datasource) routes to matching `db_*`; only
  `platform-system` has a live `spring.datasource.dynamic` block (`primary: user`, `strict: true` — unknown `@DS` throws). `platform-gateway` sets
  `spring.datasource.dynamic.enabled: false`.
- **Trap — platform-system rw conflict:** `platform-system/application.yaml` also declares `spring.datasource.rw.enabled: ${RW_ENABLED:true}` (`.env.example`
  sets `RW_ENABLED=true`) and six `spring.datasource.rw.groups.*`; because `platform/common/data` pulls in `data-rw`, `ReadWriteAutoConfiguration` registers
  `ReadWriteDatasourceConflictChecker`, which scans `com.cognora` beans for `@DS` and throws `IllegalStateException` at startup when rw groups coexist with
  dynamic datasources. Treat `platform-system` as dynamic/`@DS`; don't copy this config or assume rw routing works there; don't "fix" it or copy it elsewhere.
- **Read-write separation:** `@Master`/`@Slave` in `platform/common/data-rw` (`com.cognora.platform.common.data.rw.annotation`); `data-rw-stub` is the no-op
  variant. Query → `@Slave`, command → `@Master`; all auto-config gated on `spring.datasource.rw.enabled=true`. Standard form (`platform-product`):
  `spring.datasource.dynamic.enabled=false` + `spring.datasource.rw.*` (`default-target: MASTER`, one group per service). Seven services: `platform-product`
  (`product`, `db_product`), `scm-order` (`order`, `db_order`), `platform-inventory` (`inventory`, `db_inventory`), `scm-warehouse` (`warehouse`,
  `db_warehouse`), `scm-supplier` (`supplier`, `db_supplier`), `scm-purchase` (`purchase`, `db_purchase`), `lms-tms` (`logistics`, `db_logistics`). Others stay
  inert single-datasource (`ecom-analytics` uses `common/data-rw-stub`).
- Slave URL defaults `${DB_SLAVE_HOST:${DB_HOST:localhost}}`, so without a replica reads hit primary. All seven expose `GET /actuator/readwrite`; six Phase-1
  services pin YAML via `ReadWriteApplicationConfigTest` (CI never boots a context). Guide: `docs/guides/READ_WRITE_SEPARATION_GUIDE.md`; VM checklist:
  `docs/operations/OPERATIONS_MANUAL.md` (`scm-order` still ships unactivated `application-readwrite.yml`).
- **Shared ecom DBs:** `ecom-member`→`db_user`, `ecom-payment`→`db_finance`, `ecom-mall` + `ecom-order-center` + `ecom-live`→`db_order`,
  `ecom-fulfillment`→`db_warehouse`, `ecom-promotion`→`db_promotion`, `ecom-analytics`→`db_analytics`; `ecom-search` has no relational DS (Elasticsearch only).
  Seeding/altering one DB affects several services.
- **CQRS & tx:** cross-DB work belongs in `service/query/` + `service/command/`; `*CrossDatabase*Service` exists only in `platform-system`
  (User/Role/Dept/Permission); no cross-DB joins. Seata AT via `@GlobalTransactional`; every DB needs `undo_log`
  (`scripts/db/microservices/020_undo_log_tables.sql`).

## Other invariants

- **Inventory hot path:** Redis Lua only (`platform/common/cache/src/main/resources/lua/inventory/`: `deduct_stock.lua`, `add_stock.lua`, `seckill.lua`); never
  query PostgreSQL in a hot path; reservation timeout 900s (auto-release). Two-level cache Caffeine L1 → Redis L2; inventory Redis-only, short TTL (~30s).
- **Idempotency:** `com.cognora.platform.common.lock.IdempotentAspect` (`platform/common/cache`, SpEL key) vs
  `com.cognora.platform.common.security.idempotent.IdempotentAspect` (`platform/common/web`, `Idempotent-Token` header); both Redis TTL, key deleted on failure.
- **Optional subsystems default off** (each once broke every context when unconditional): `security.uaa.enabled` (platform-auth only: OAuth2 AS +
  `CustomUserDetailsService`), `security.mtls.enabled` (needs `certificates/*.p12`), `security.oauth2.pkce.enabled`, `security.permission-checker.enabled`
  (platform-system), `tenant.quota-checker.enabled`, `cognora.cache.two-level.enabled`, `datasync.enabled` (`KafkaTemplate<String,String>` injection can never
  resolve).
- **MyBatis-Plus soft delete** is global: `logic-delete-field: deleted`, delete value `1`, not-deleted `0`. **Kafka env vars vary:** `KAFKA_BOOTSTRAP` (default
  `localhost:9093`), `KAFKA_SERVERS` (default `localhost:9092`), `KAFKA_HOST`/`KAFKA_PORT`; `.env.example` defines only `KAFKA_SERVERS`.

## API contract notes

- **Gateway:** explicit routes only for auth/system/common (`StripPrefix=1`); rest uses Nacos discovery locator `/<project>-<domain>/**`
  (`/platform-auth/api/auth/**` → `/api/auth/**`, `/platform-system/api/system/**` → `/api/system/**`, `/scm-order/api/v1/**`, `/platform-inventory/api/v1/**`,
  ...). Transitional `/scm-*` aliases sit behind `cognora.gateway.prefix-aliases.enabled=false` (enabling registers `order: -1` and shadows the locator).
- **OpenAPI:** services publish JSON at `/api/public/v3/api-docs` but requests **must carry `X-Tenant-Id`** (TenantFilter required=true rejects otherwise).
  Swagger UI is off by default (`springdoc.swagger-ui.enabled=false`), no HTML; `platform-message` has no doc. `scripts/ci/check_openapi_drift.py` pins
  `lms-tms`/`platform-inventory` mappings to `docs/api/openapi-scm-logistics.json` / `openapi-scm-inventory.json` — update snapshots with controller changes.
  Other services pin fragments in tests (`FinanceOpenApiCurrencyContractTest`, `AuditControllerContractTest`, ...).
- **Pagination:** order and inventory do **not** return `PageResult`; `POST .../query` takes `pageNum`/`pageSize` (order) or `page`/`size` (inventory) and
  returns raw MyBatis-Plus `Page` echo (`records/total/size/current`). Inventory reservation controller returns bare literals, not an envelope. `ApiResponse` is
  `@JsonInclude(NON_NULL)`; missing `data` means success.
- **Order timestamps:** `ord_order.create_time` is `timestamptz` deployed (not `TIMESTAMP` in `scripts/db/microservices/012_db_order.sql`); Postgres session is
  UTC while containers run `TZ=Asia/Shanghai`. Bare `LocalDateTime` shifts day/hour buckets and range filters 8h. Use `com.cognora.scm.order.util.SqlTime`
  (`create_time at time zone <zone>`, bind `{0}::timestamptz` from `SqlTime.absolute(...)`); pinned by `OrdOrderDashboardQueryServiceTest` and
  `TenantInterceptorTest`.

## Database

- **Initialising:** Windows `.bat` reads `DB_HOST`/`DB_PORT`/`DB_USER` (default admin) + `PGPASSWORD`; Linux/macOS `.sh` reads
  `PG_HOST`/`PG_PORT`/`PG_ADMIN_USER` + `PG_ADMIN_PASSWORD` (no default):

  ```bash
  # Windows
  set PGPASSWORD=admin123 && cd scripts\db && init-all-databases.bat
  # Linux/macOS/Git Bash
  export PG_ADMIN_USER=admin PG_ADMIN_PASSWORD=admin123 && cd scripts/db && ./init-all-databases.sh
  ```

  `.bat` creates 20 DBs (incl `db_tenant`, `db_agent`, `db_browser_agent`); `.sh` creates 19 (omits `db_tenant`). Neither creates `db_document` (create manually
  + Flyway migrations). Agent runtimes create their own tables on startup; their schemas stay in separate repos.
- **Windows `tenant_id` trap:** `028_add_tenant_id_columns.sql` is invoked only by `.sh` on 7 DBs (`db_product`, `db_inventory`, `db_order`, `db_warehouse`,
  `db_logistics`, `db_supplier`, `db_audit`). Base scripts inline `tenant_id` only for `db_product`/`db_finance`/`db_purchase`; `.bat` skips 028, leaving
  `db_order`, `db_inventory`, `db_warehouse`, `db_logistics`, `db_supplier`, `db_audit` without columns → reads fail `column "tenant_id" does not exist` and
  `scripts/db/ci_validate_tenant_id.sql` fails. Apply 028 manually to those seven DBs after `.bat` (or use `.sh`).
- **Seed data:** `scripts/db/seed/seed-all.bat|sh` (idempotent fixed-UUID SQL) creates current-month partitions and missing `tenant_id`/`deleted` columns;
  tenant `019a0aee-0000-7000-8000-000000000002` (`default`; point the web repo's `NEXT_PUBLIC_DEFAULT_TENANT_ID` at it). Permission seeds:
  `035_agent_permissions.sql`, `036_ecom_admin_permissions.sql`, `043_ecom_admin_permissions_batch2.sql`.
- **Bootstrap vs migrations:** `scripts/db/microservices/NNN_*.sql` are old one-time bootstrap scripts (numbering gaps/duplicates — `022` and `028` appear
  twice; init scripts list files explicitly, don't assume lexical order). `scripts/db/migrations/<svc>_NNN_<topic>.sql` (plural dir) is the shared incremental
  track for services without per-service Flyway (`finance_001..003`, `lms_001..004`, `audit_003`/`audit_004_audit_log_request_nonce`, `tenant_003`, numbered
  `00x` platform patches); init scripts wire only inventory `009`/`013`, service-prefixed files are applied manually with the header's `psql` command, CI
  applies `007`+`008` inline. "Did I apply it?" is manual.
- **Per-service Flyway** at `<domain>/<name>/service/src/main/resources/db/migration/` (flat `platform/agent`, `ecom/live`:
  `<module>/src/main/resources/db/migration/`); files use `V...__*.sql` (`V1__...`, `V1_0_0__...`). Services with migrations: ecom analytics, fulfillment, live,
  mall, member, order-center, payment, promotion; platform agent, document, file, inventory, message, notify, product, system, tenant; scm supplier, warehouse.
  `ecom-analytics` also has `resources/clickhouse/V1__*.sql`. No migration SQL: platform audit, platform approval, scm finance, scm order, scm purchase,
  lms-tms.
- **Flyway rules (build-enforced):** Boot 4 split auto-config into `spring-boot-flyway`; a module owning `db/migration/*.sql` must declare
  `spring-boot-starter-flyway` **and** `flyway-database-postgresql` (`flyway-core` 13.x has only H2/SQLite plugins). `com.scm.parent/pom.xml`'s
  `maven-antrun-plugin` fails modules lacking the starter. Every module with migrations needs explicit `spring.flyway` because bootstrap DBs are non-empty:
  `baseline-on-migrate: true`, `baseline-version: 0` (else V1 skipped), `validate-on-migrate: true`, `out-of-order: false`. Shared `db_system` uses
  `flyway_history_file`/`flyway_history_message`; `ecom/live` uses `flyway_history_live`; `platform-agent` uses `flyway_history_agent`. Migrations must be
  idempotent (`IF NOT EXISTS`, etc.).
- **Where to add schema changes:** per-service Flyway service → `V...__*.sql` there, never in `scripts/db/microservices/`; services without a Flyway dir
  (finance, audit, lms-tms — verify module resources first) → `scripts/db/migrations/<svc>_NNN_<topic>.sql`.
- **`data_scope` has two encodings — do not unify:** `sys_role.data_scope` is numeric `SMALLINT` (1=ALL…5=SELF; matches `003_db_permission.sql`,
  `SysUserRoleMapper#MIN(r.data_scope)` `Integer`, seed `1/3/4`); `sys_user.data_scope` is `VARCHAR` name (`ALL`/`DEPT`/`DEPT_AND_SUB`/`SELF`/`CUSTOM`,
  `SysUser#dataScope` `String`). Only converter: `DataScopeConstants#nameOf`; `014_data_scope_column_types.sql` fixes drifted DBs;
  `scripts/db/ci_validate_data_scope.sql` asserts both.
- **Partitioning:** partitioned tables `ord_order` (`create_time`), `inv_reservation` (`reserved_at`), `inv_log` (monthly), `sup_purchase_order`
  (`create_time`). **UNIQUE constraints must include the partition key** (`ord_order(order_no, create_time)`, `inv_reservation(reservation_no, reserved_at)`,
  `sup_purchase_order(purchase_no, create_time)`); cross-partition uniqueness is enforced via Redis. `inv_reservation` is in `db_inventory`,
  `sup_purchase_order` in `db_supplier` — not `db_order`.
- **Retention/maintenance:** `scripts/db/partition/create-partitions.sh` (next 3 months), `drop-old-partitions.sh` (24-month retention),
  `scripts/db/retention/apply-retention.sh` (audit 2y, login 1y, api logs 90d, notify 6mo, order events 3y), `scripts/db/quality/check-quality.sh`.
  `deploy/maintenance/run-maintenance.sh` only calls them (never inlines SQL): compose `db-maintenance` (`maintenance` profile) runs `loop` (monthly create +
  create-audit, weekly drop + retention); `deploy/k8s/db-maintenance-cronjob.yml` has monthly `0 3 1 * *` (`once all`) and weekly `0 3 * * 1` (`once drop` then
  `once retention`, both always run, non-zero if either failed). ConfigMap `db-maintenance-scripts` is a copy of repo scripts — refresh it; runner uses script
  env names `DB_HOST`/`DB_PORT`/`DB_USER`/`DB_PASSWORD` + `CH_*`, not `PG*`.

## Testing & coverage

- JUnit 5 + Mockito. Parent POM surefire sets `<excludedGroups>integration</excludedGroups>`, so `@Tag("integration")` tests are skipped by default (POM setting
  wins over `-DexcludedGroups=`); they need Docker/Testcontainers. `AbstractIntegrationTest` (`platform/common/core`) references missing `db/init-test.sql`.
- Testcontainers 2.x: `testcontainers` / `testcontainers-postgresql` / `testcontainers-kafka`; classes `org.testcontainers.postgresql.*` /
  `org.testcontainers.kafka.*` (old `org.testcontainers.containers.*` are deprecated shims).
- **CI never boots business Spring contexts**; `build` runs Mockito units, except `platform-agent`'s `AgentServiceApplicationTest` (boots BFF with H2,
  discovery/task-center disabled). `@ContextSmokeTest` was withdrawn because ecom-payment/ecom-order-center contexts couldn't start; H2 driver +
  `dubbo-registry-multicast` remain on test classpath. Reintroduce only with a context that starts. **When touching wiring, boot the service locally** — CI
  won't catch missing `@Service`, ambiguous beans, unsatisfied deps. Hardest is `scm-order`: needs PostgreSQL, Redis, RabbitMQ (`RabbitAdmin` declares queues at
  startup), Nacos (Dubbo consumers like `InventoryDubboService`), reachable XXL-Job admin (`XxlJobConfig` rejects empty `xxl.job.admin.addresses`) and
  dynamic-datasource primary (`spring.datasource.dynamic.datasource.master.*`), else MyBatis fails "Property 'sqlSessionFactory' or 'sqlSessionTemplate' are
  required".
- Don't reintroduce two `platform/common` idioms: `@ConditionalOnMissingBean` on `@Component`/`@Service` self-excludes (put fallback in `@AutoConfiguration`
  listed in `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`); `@ConditionalOnBean(...)` in component-scanned `@Configuration`
  evaluates before auto-configuration (always false for auto-configured types).
- **Coverage ratchet:** `jacoco.skip=true` default ⇒ plain `mvn verify` doesn't run coverage checks. The `coverage-gate` CI job reads per-module line/branch
  minimums from `scripts/ci/coverage-baseline.tsv` and runs `mvn verify -f com.scm.parent/pom.xml -pl <row> -Djacoco.skip=false -Djacoco.line.minimum=...
  -Djacoco.branch.minimum=...`. Current rows (line/branch): `../platform/gateway` 0.718/0.549, `../ecom/payment/service` 0.712/0.664,
  `../ecom/order-center/service` 0.565/0.523, `../platform/common/web` 0.208/0.177; long-term target 0.70/0.60. **Numbers may only go up:** add tests then raise
  row; only deliberate test/code removal lowers one, with reason recorded in TSV. Unlisted modules aren't gated. The job installs BOM + root aggregator and
  gated modules' deps with `-am` (else `-pl` can't resolve reactor siblings). Details: `docs/development/COVERAGE_GATE.md`.

## CI, releases, Kubernetes

- `.github/workflows/maven-build.yml` (push/PR to `master`/`develop`) jobs: `build`, `coverage-gate`, `code-quality`, `security-scan`, `docker-build`,
  `deploy-dev`, `deploy-prod`. PR `build` runs `mvn clean test-compile test`; push also runs `mvn clean verify` + Codecov (still skips JaCoCo; coverage only in
  `coverage-gate`). `build` also runs `python3 scripts/ci/check_openapi_drift.py`, `check_permission_annotation_drift.py` (+ self-test),
  `check_port_conflicts.py`, `scripts/gen_ecom_k8s_manifests.py --check`.
- **Push-only DB validation:** init DBs and run `scripts/db/ci_validate_tenant_id.sql` against 14 DBs (`db_user`, `db_org`, `db_permission`, `db_product`,
  `db_inventory`, `db_order`, `db_warehouse`, `db_logistics`, `db_supplier`, `db_purchase`, `db_finance`, `db_audit`, `db_notify`, `db_approval`; expects 46
  tables with `tenant_id`, incl `sys_audit_log`, `sys_sensitive_operation_log`); `db_document`/`db_analytics` not in loop. Also applies `migrations/007`+`008`
  to `db_permission` and runs `scripts/db/ci_validate_tenant_admin_scope.sql` (`ROLE_TENANT_ADMIN` holds no `tenant:*`; no `menu:tenant%` for non-platform
  roles).
- `code-quality` needs `SONAR_ORG` (else skipped); `security-scan` is OWASP dependency-check with `continue-on-error`; `docker-build` builds 16 images (platform
  auth/gateway/system/product/inventory/agent/approval/audit/notify/tenant, scm order/warehouse/supplier/finance/purchase, lms-tms); deploy jobs roll only
  auth/gateway/system (`deploy-dev` from `develop`, `deploy-prod` from `master`, required reviewers + `production-deploy` lock). Enterprise/browser agent images
  are in their own repos.
- **Releases are tag-driven; no changelog file.** GitHub Releases are source of truth, notes generated from PR labels (`.github/release.yml` fed by
  `.github/labeler.yml`). Never edit versions by hand — `scripts/release/cut-release.ps1|sh` bumps all modules via versions-maven-plugin, commits, tags, pushes.
  `release-docker.yml` rejects a tag unless on `master`, `maven-build.yml` is green for it, and every `pom.xml` declares it
  (`scripts/ci/check_release_version.py`). Images go to GHCR with SBOM + provenance; release carries `release-manifest.txt` with digests.
- **Kubernetes:** `deploy/k8s/` mixes styles, sometimes both single-file `<svc>.yaml` and split `<svc>-deployment.yml` + `<svc>-service.yml` (plus
  `_helpers.tpl`/`configmap.yml`/`namespace.yml`/`secrets.yml`/`multi-az-topology-spread.yaml`) — check both. Helm: `deploy/helm/cognora-aura-platform`; ArgoCD:
  `deploy/argocd`; health: `/actuator/health` per service port. **Ecom manifests are generated — never hand-edit:** 9 `deploy/k8s/ecom-*.yaml` come from `python
  scripts/gen_ecom_k8s_manifests.py` (derives port/DB/env from `application.yml`, pins shared DB table; `ecom-search` has no DB); regenerate, `--check` runs in
  `build`; they have not been deployed to a real cluster — starting point, not proof of deployability.

## Remaining rules & docs

- Don't bump Boot/Cloud without checking SCA; no cross-DB logic outside `service/query/` + `service/command/`; no UNIQUE on a partitioned table without the
  partition key; don't hand-edit generated ecom k8s manifests or module versions, or reintroduce a `CHANGELOG.md`; don't commit `.env` or write the deployment
  VM password into the repo.
- `docs/README.md` (reading order, Chinese); `docs/design/ARCHITECTURE.md`, `CQRS_ARCHITECTURE.md`, `ADR.md`; `docs/development/DEVELOPMENT_STANDARDS.md`;
  `docs/multi-tenant/MULTI_TENANT_GUIDE.md`; `docs/technical/API_DESIGN.md`, `DATABASE_DESIGN.md`; `docs/operations/OPERATIONS_MANUAL.md` + `runbooks/`;
  `docs/guides/READ_WRITE_SEPARATION_GUIDE.md`; `docs/development/COVERAGE_GATE.md`; `docs/security/PERMISSION_RESOLUTION_CONTRACT.md`. `README.md` is accurate;
  `QUICK_START.md` is Chinese and stale (omits `-f com.scm.parent/pom.xml`).
- Agent skills are **not** vendored here — no `.opencode/` directory; the `skill` tool loads from global OpenCode config, and there is no in-repo plugin system.
