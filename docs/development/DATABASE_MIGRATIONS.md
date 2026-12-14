# 数据库初始化与迁移规范

> 平台的 PostgreSQL 结构有三个来源：**初始化基线**（`scripts/db`）、**服务 Flyway
> 迁移**（各服务 `resources/db/migration`）、**种子数据**（`scripts/db/seed`）。
> 改动任何一层之前先读本文。表结构全集见 [data-dictionary](../data/data-dictionary.md)。

---

## 1. 数据库归属

| 数据库 | 归属服务 | 说明 |
|---|---|---|
| db_user / db_org / db_permission | platform-system（`@DS` 多数据源） | 用户、组织、RBAC |
| db_approval / db_audit / db_notify | platform-approval / audit / notify | |
| db_system | platform-file / platform-message | 共享库 |
| db_product / db_inventory | platform-product / inventory | |
| db_order | **scm-order + ecom-mall + ecom-order-center + ecom-live** | 共享库，任何 schema 变更四个服务都受影响 |
| db_warehouse | scm-warehouse + ecom-fulfillment | 共享库 |
| db_logistics | lms-tms | |
| db_supplier / db_purchase / db_finance | scm-supplier / purchase / finance；ecom-payment 也写 db_finance | |
| db_tenant / db_promotion / db_analytics | platform-tenant / ecom-promotion / ecom-analytics | |
| db_agent / db_browser_agent | platform-agent / browser runtime | |

> **没有** db_member / db_payment / db_mall：电商层共用上面的核心库（ecom-member→db_user）。

## 2. 三层脚本

### 2.1 初始化基线 `scripts/db/microservices/`

一次性建库建表（`NNN_db_*.sql`），由 `init-all-databases.{sh,bat}` 依次执行；
`init-all-databases.sh` 里维护 `DATABASES` 列表（19 个库，含 db_system/db_agent/db_browser_agent）。
这一层是**基线快照**，日常演进不要在基线脚本里追加 ALTER。

### 2.2 增量迁移 `scripts/db/migrations/`

按 `NNN_描述.sql` 排列的 psql 脚本（tenant_id 回填、索引、批次管理等），
与 `init-all-databases.sh` 的 apply 列表对应。

### 2.3 服务 Flyway `*/src/main/resources/db/migration/`

- 服务自有 schema 走 Flyway（`V<n>__*.sql`），`validate-on-migrate: true`、
  `out-of-order: false`（见各服务 application.yml）。
- **共用库的服务各自使用独立的 history 表**，避免互相认为"迁移已执行"：
  platform-agent → `flyway_history_agent`；platform-message → `flyway_history_message`；
  ecom-live → `flyway_history_live`；ecom-mall/member/payment/order-center/fulfillment/promotion
  → `flyway_history_<svc>`；其余默认 `flyway_schema_history`。
- 新增共用库服务时必须自定义 history 表名，否则 Flyway 会跳过整套本服务迁移。

### 2.4 种子数据 `scripts/db/seed/`

权限目录、演示数据等（`0NN_*.sql`，42 个文件）。权限相关种子的编号即权限码的
登记顺序；新增端点要同时追加权限种子（参考 `035_agent_permissions.sql`、
`036_ecom_admin_permissions.sql`）。

## 3. 已知陷阱

1. **`init-all-databases.bat` 有 tenant_id 缺陷**：它会在 6 个业务库上漏掉
   tenant_id 列（AGENTS.md 的 Database 一节有说明）。用 `.bat` 初始化后必须检查，
   或直接用 `.sh` 并把 Track A（`028_add_tenant_id_columns.sql`）应用到 `db_audit` 等库，
   否则审计读请求会报 `column "tenant_id" does not exist`。
2. **多租户约束**：业务表必须有 `tenant_id UUID NOT NULL`，INSERT 由
   `AuditMetaObjectHandler` 自动填；写新表时漏列会让租户插件把查询改写到不存在的列。
3. **共享库变更通知**：改 db_order 必须同时通知 scm-order / ecom-mall / ecom-order-center / ecom-live
   （见 [POSITIONING_DECISION](../product/POSITIONING_DECISION.md) §4）。
4. **字典同步**：改完 schema 后刷新 `docs/data/data-dictionary.md`（当前由脚本从上述三层生成）。

## 4. 变更流程

1. 判定归属：服务自有库 → Flyway `V<n>__`；共享库 → 先对齐所有使用方，再选一个"主服务"的 Flyway 落地。
2. 本地验证：`init-all-databases.sh` + `mvn test`（租户隔离测试会抓大部分漏列问题）。
3. 提交时同步：表结构脚本 + 权限/种子 + data-dictionary + 相关 docs。
4. 生产执行：Flyway 随服务启动自动执行；`scripts/db/migrations` 的脚本走发布窗口人工执行。
