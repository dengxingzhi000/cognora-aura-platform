# SCM Platform Database Design - Phase 1.5 Summary

## 📊 Overview

本文档汇总了 SCM Platform 数据库设计的 **Phase 1** 和 **Phase 1.5** 的完整成果。

---

## 🎯 设计目标

- **多租户SaaS平台**：支持中大规模业务（日订单 5k-5w）
- **数据隔离**：基于 tenant_id 的共享表方案
- **微服务架构**：12个业务数据库 + 1个租户管理数据库
- **高性能**：分区表、索引优化、批次管理
- **业务完整性**：涵盖商品、库存、订单、仓储、物流、供应商、财务全流程

---

## 📂 Database Architecture

```
SCM Platform Databases (13个数据库)
├── 001-009: 基础支撑数据库（已有）
│   ├── db_user         (用户)
│   ├── db_org          (组织)
│   ├── db_permission   (权限)
│   └── ... (其他基础库)
│
├── 010-015: 核心业务数据库（Phase 1）
│   ├── 010_db_product     (商品服务，7张表)
│   ├── 011_db_inventory   (库存服务，5张表 + 扩展5张)
│   ├── 012_db_order       (订单服务，5张表)
│   ├── 013_db_warehouse   (仓储服务，7张表)
│   ├── 014_db_logistics   (物流服务，5张表)
│   └── 015_db_supplier    (供应商服务，5张表 + 扩展5张)
│
└── 016-017: 平台支撑数据库（Phase 1.5）
    ├── 016_db_tenant      (多租户管理，7张表)
    └── 017_db_finance     (财务结算，8张表)
```

---

## 📋 Phase 1 - 核心业务数据库

### 1. **商品服务** (010_db_product.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| prod_category | 商品分类 | 5级分类树、自引用 |
| prod_brand | 品牌 | 品牌库 |
| prod_spu | 标准产品单元 | SPU主表 |
| prod_sku | 库存单元 | SKU、JSONB属性 |
| prod_attribute_template | 属性模板 | 动态属性配置 |

**特性**：
- ✅ pg_trgm 全文搜索
- ✅ JSONB 灵活属性
- ✅ 多品牌多分类支持

### 2. **库存服务** (011_db_inventory.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| inv_inventory | 实时库存 | 乐观锁、库存平衡约束 |
| inv_reservation | 库存预占（分区） | 15分钟自动释放 |
| inv_log | 库存流水（分区） | 月度分区 |
| inv_snapshot | 库存快照 | 每日快照 |
| inv_alert | 库存告警 | 低库存/缺货告警 |

**函数**：
- `fn_deduct_stock()` - 原子扣减库存
- `fn_release_reservation()` - 释放预占

### 3. **订单服务** (012_db_order.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| ord_order（分区） | 订单主表 | 月度分区、JSONB地址 |
| ord_order_item | 订单明细 | 价格快照 |
| ord_status_history | 状态历史 | 自动记录状态变更 |
| ord_payment | 支付记录 | 第三方支付集成 |
| ord_refund | 退款/退货 | JSONB证据图片 |

**特性**：
- ✅ Spring State Machine 状态流转
- ✅ 自动触发器记录状态变更
- ✅ 订单号生成函数

### 4. **仓储服务** (013_db_warehouse.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| wms_warehouse | 仓库 | 4种仓库类型 |
| wms_location | 库位 | 层级结构（区-架-层-位） |
| wms_inbound | 入库单 | 多来源（采购/退货/调拨） |
| wms_inbound_item | 入库明细 | 质量状态 |
| wms_outbound | 出库单 | JSONB拣货路径优化 |
| wms_outbound_item | 出库明细 | - |
| wms_wave_picking | 波次拣货 | 路径优化率 |

**特性**：
- ✅ 拣货路径优化（TSP问题）
- ✅ 波次合并拣货

### 5. **物流服务** (014_db_logistics.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| tms_carrier | 物流商 | API配置 |
| tms_waybill | 运单 | JSONB地址、签收信息 |
| tms_tracking | 物流轨迹 | GPS坐标 |
| tms_route | 配送路线 | 路径优化算法（TSP/GA/ACO） |
| tms_delivery_area | 配送区域 | 时效规则 |

**特性**：
- ✅ PostGIS地理坐标
- ✅ 轨迹自动推送/手动录入

### 6. **供应商服务** (015_db_supplier.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| sup_supplier | 供应商 | 信用评级（A+~D） |
| sup_purchase_order（分区） | 采购单 | 月度分区 |
| sup_purchase_order_item | 采购明细 | - |
| sup_supplier_evaluation | 供应商评价 | 季度/月度评价 |
| sup_settlement | 对账单 | UUID数组存采购单IDs |

**特性**：
- ✅ 供应商评级系统
- ✅ 绩效统计视图

---

## 🚀 Phase 1.5 - 多租户与高级功能

### 7. **多租户支撑** (016_db_tenant.sql) ⭐

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| tenant | 租户主表 | 试用/正式/暂停状态 |
| tenant_package | 租户套餐 | 基础/专业/企业/旗舰版 |
| tenant_subscription | 租户订阅 | 月付/年付、自动续费 |
| tenant_resource_quota | 资源配额 | 用户数/SKU数/订单量/存储/API |
| tenant_config | 租户配置 | JSONB灵活配置 |
| tenant_feature | 功能开关 | Beta功能、使用次数限制 |
| tenant_operation_log（分区） | 操作日志 | 月度分区 |

**核心函数**：
- `fn_check_tenant_quota()` - 配额检查

**视图**：
- `v_tenant_quota_usage` - 配额使用情况
- `v_expiring_tenants` - 即将过期租户（30天内）

### 8. **财务结算** (017_db_finance.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| freight_rule | 运费规则 | 首重/续重、满额免运费 |
| freight_calc_record（分区） | 运费计算记录 | JSONB计算详情 |
| settlement_order | 结算单 | 采购/销售/物流结算 |
| settlement_item | 结算明细 | 关联订单/采购单/运单 |
| invoice | 发票 | 增值税专票/普票/电子票 |
| payment_record（分区） | 付款记录 | 银行/支票/现金/承兑/电汇 |
| reconciliation_record | 对账记录 | 差异检测 |
| platform_service_fee | 平台服务费 | 交易佣金/存储/API费用 |

**核心函数**：
- `fn_calculate_freight()` - 运费计算引擎

**视图**：
- `v_accounts_receivable` - 应收账款汇总
- `v_accounts_payable` - 应付账款汇总

---

## 🔧 Phase 1.5 - 扩展功能

### 扩展1：库存批次管理 (002_add_inventory_batch_management.sql)

| 表名 | 说明 | 适用场景 |
|-----|------|---------|
| inv_batch | 批次管理 | 食品/药品（保质期管理） |
| inv_lot | 批号管理 | 医药/食品（质量追溯） |
| inv_serial | 序列号管理 | 电子产品/奢侈品（一物一码） |
| inv_batch_flow（分区） | 批次流水 | 月度分区 |
| inv_serial_trace | 序列号流转 | 全流程追溯 |

**核心算法**：
- `fn_pick_batch_fefo()` - FEFO（先过期先出）选批算法
- `fn_update_near_expiry_alert()` - 自动临期告警（触发器）

**视图**：
- `v_near_expiry_inventory` - 临期商品汇总（30天内）
- `v_batch_inventory_summary` - 批次库存汇总

### 扩展2：采购审批流程 (003_add_purchase_approval_workflow.sql)

| 表名 | 说明 | 关键特性 |
|-----|------|---------|
| purchase_request | 采购申请单 | 常规/紧急/零星采购 |
| purchase_request_item | 申请明细 | 推荐供应商、质量要求 |
| purchase_request_approval | 审批记录 | 同意/拒绝/转审/退回 |
| purchase_approval_config | 审批流程配置 | JSONB多级审批节点 |
| purchase_approval_task | 审批待办 | 超时提醒 |

**核心函数**：
- `fn_submit_purchase_request()` - 提交申请（启动审批）
- `fn_approve_purchase_request()` - 审批处理

**视图**：
- `v_my_approval_tasks` - 我的待审批任务

### 扩展3：多租户改造 (001_add_tenant_id_to_business_tables.sql)

**改造内容**：
- ✅ 所有业务表添加 `tenant_id UUID NOT NULL`
- ✅ 添加外键约束 `FOREIGN KEY (tenant_id) REFERENCES tenant(id)`
- ✅ 重建索引，将 tenant_id 作为首列
- ✅ 修改唯一约束，包含 tenant_id

**涉及表数量**：34张业务表

---

## 📊 数据统计

### Phase 1 + Phase 1.5 总计

| 分类 | 数据库数 | 表数量 | 分区表 | 视图 | 函数 |
|-----|---------|--------|-------|------|------|
| **核心业务** | 6 | 34 | 6 | 4 | 4 |
| **多租户支撑** | 1 | 7 | 1 | 2 | 1 |
| **财务结算** | 1 | 8 | 2 | 2 | 1 |
| **批次管理扩展** | - | 5 | 1 | 2 | 2 |
| **审批流程扩展** | - | 5 | 0 | 1 | 2 |
| **合计** | **8** | **59** | **10** | **11** | **10** |

---

## 🏗️ 技术特性

### 核心技术栈

| 技术 | 用途 | 示例 |
|-----|------|------|
| **UUID v7** | 时间有序主键 | 后端 UUIDv7Util 生成 |
| **PostgreSQL 16+** | 关系型数据库 | JSONB, 分区表, 触发器 |
| **JSONB** | 灵活数据存储 | 地址、属性、配置、轨迹 |
| **Range Partitioning** | 数据分区 | 按月分区（订单、日志、流水） |
| **GIN Index** | JSONB索引 | 高效查询JSON字段 |
| **PostGIS** | 地理坐标 | 物流轨迹、配送路线 |
| **pg_trgm** | 全文搜索 | 商品名称模糊搜索 |
| **Triggers** | 自动化 | 状态变更记录、临期告警 |
| **Foreign Keys** | 数据完整性 | 租户隔离、关联约束 |
| **CHECK Constraints** | 业务规则 | 金额非负、库存平衡 |

### 性能优化

1. **分区表策略**：
   - 订单、支付、日志、流水按月分区
   - 自动扩展：需定期添加新分区

2. **索引策略**：
   - 所有查询字段添加索引
   - 多租户查询：`(tenant_id, ...)`
   - 部分索引：`WHERE NOT deleted`

3. **JSONB优化**：
   - 使用 `->` 和 `->>` 操作符
   - GIN索引加速JSON查询
   - 避免过度使用JSONB

4. **乐观锁**：
   - 库存表使用 `version` 字段
   - 避免并发更新冲突

---

## 🔒 数据隔离策略

### 多租户隔离方案

**选择方案：共享表 + tenant_id**

| 优势 | 劣势 |
|-----|------|
| ✅ 运维成本低 | ⚠️ 需应用层严格过滤 |
| ✅ 资源利用率高 | ⚠️ 数据隔离依赖代码 |
| ✅ 备份恢复简单 | - |
| ✅ 适合中大规模 | - |

### 安全增强（可选）

```sql
-- PostgreSQL Row Level Security (RLS)
ALTER TABLE ord_order ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation ON ord_order
    USING (tenant_id = current_setting('app.tenant_id')::UUID);
```

---

## 📦 部署指南

### 1. 初始化顺序

```bash
# Step 1: 创建基础数据库
psql -U postgres -c "CREATE DATABASE db_tenant WITH ENCODING = 'UTF8';"

# Step 2: 初始化租户管理
psql -U postgres -d db_tenant -f 016_db_tenant.sql

# Step 3: 创建核心业务数据库
for i in {010..015}; do
    DB_NAME=$(grep "CREATE DATABASE" ${i}_*.sql | head -1 | awk '{print $3}')
    psql -U postgres -c "CREATE DATABASE ${DB_NAME} WITH ENCODING = 'UTF8';"
    psql -U postgres -d ${DB_NAME} -f ${i}_*.sql
done

# Step 4: 创建财务数据库
psql -U postgres -c "CREATE DATABASE db_finance WITH ENCODING = 'UTF8';"
psql -U postgres -d db_finance -f 017_db_finance.sql

# Step 5: 执行迁移脚本
psql -U postgres -d db_product -f migrations/001_add_tenant_id_to_business_tables.sql
psql -U postgres -d db_inventory -f migrations/002_add_inventory_batch_management.sql
psql -U postgres -d db_supplier -f migrations/003_add_purchase_approval_workflow.sql
```

### 2. 初始数据

```sql
-- 创建默认租户
INSERT INTO tenant (id, tenant_code, tenant_name, status, admin_username)
VALUES (
    gen_random_uuid(),
    'DEFAULT',
    '默认租户',
    1,
    'admin'
);

-- 创建默认套餐
INSERT INTO tenant_package (package_code, package_name, package_level, ...)
VALUES ('BASIC', '基础版', 1, ...);
```

---

## 🔄 定期维护任务

### 每日任务

1. **配额重置**：
   ```sql
   UPDATE tenant_resource_quota
   SET current_orders_today = 0,
       current_api_calls_today = 0
   WHERE last_order_reset_date < CURRENT_DATE;
   ```

2. **临期商品扫描**：
   ```sql
   -- 触发器自动处理，或定时任务强制扫描
   SELECT * FROM v_near_expiry_inventory;
   ```

### 每月任务

1. **添加新分区**：
   ```sql
   -- 订单表
   CREATE TABLE ord_order_2025_04 PARTITION OF ord_order
       FOR VALUES FROM ('2025-04-01') TO ('2025-05-01');

   -- 其他分区表同理
   ```

2. **生成平台服务费**：
   ```sql
   -- 计算上月交易量，生成服务费账单
   INSERT INTO platform_service_fee (...);
   ```

### 季度任务

1. **供应商评价**：
   ```sql
   -- 生成季度供应商评价
   INSERT INTO sup_supplier_evaluation (...);
   ```

2. **数据归档**：
   ```bash
   # 归档1年前的分区
   pg_dump --table=ord_order_2024_01 > archive/ord_order_2024_01.sql
   DROP TABLE ord_order_2024_01;
   ```

---

## 🚧 后续规划

### Phase 2（未来6-12个月）

1. **高级功能**：
   - ⏳ 逆向物流（退货/换货）- 5-6张表
   - ⏳ APS计划系统（需求预测、补货计划）- 6-8张表
   - ⏳ 质量管理（质检、不合格品处理）- 4-5张表
   - ⏳ 报表中心（BI分析）- 数据仓库

2. **性能优化**：
   - ⏳ 读写分离（PostgreSQL主从）
   - ⏳ 缓存策略（Redis集成）
   - ⏳ 分库分表（Sharding）
   - ⏳ CQRS模式（命令查询分离）

3. **安全增强**：
   - ⏳ 字段级加密（敏感数据）
   - ⏳ 审计日志增强
   - ⏳ RLS强制启用
   - ⏳ 数据脱敏

---

## 📚 参考文档

- [PostgreSQL 16 官方文档](https://www.postgresql.org/docs/16/)
- [MyBatis-Plus 3.5.15](https://baomidou.com/)
- [Spring Boot 3.x](https://spring.io/projects/spring-boot)
- [Seata 2.2.0](https://seata.io/)
- [项目架构设计文档](../../docs/design/ARCHITECTURE.md)

---

## ⚠️ 重要提示

1. **tenant_id 必须**：所有查询必须包含 tenant_id 条件
2. **分区维护**：每月初添加下月分区
3. **备份策略**：每日增量 + 每周全量备份
4. **监控告警**：配置数据库监控（连接数、慢查询、磁盘）
5. **权限控制**：严格的RBAC + 数据权限过滤
6. **SQL审核**：上线前必须经过DBA审核

---

**Last Updated**: 2025-01-24
**Version**: Phase 1.5
**Author**: Claude Opus 4.5
