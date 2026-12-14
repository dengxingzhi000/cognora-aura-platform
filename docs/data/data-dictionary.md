# Data Dictionary

> 自动生成的基线结构字典，按来源分组：
> 1. `*/src/main/resources/db/migration/*.sql`（Flyway，服务自有 schema，先归属）
> 2. `scripts/db/microservices/*.sql`（初始化脚本；与 Flyway 重复的表不重复列出）
> 3. `scripts/db/migrations/*.sql` 中的 `ADD COLUMN` 已合并进对应表（标注 via migration）
>
> 运行中的库可能通过 Flyway 继续演进；以脚本为准，不在库下拉取。

**生成日期**: 2026-12-14

## platform-agent (Flyway) (1 tables)

### `platform_agent_task`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK |
| tenant_id | UUID | NOT NULL |
| user_id | UUID | NOT NULL |
| agent_type | VARCHAR(24) | NOT NULL |
| external_task_id | VARCHAR(128) | NOT NULL |
| status | VARCHAR(32) | NOT NULL |
| title | VARCHAR(256) | NOT NULL |
| summary | TEXT |  |
| approval_id | VARCHAR(128) |  |
| payload | JSONB | NOT NULL, DEFAULT '{}'::JSONB |
| created_at | TIMESTAMPTZ | NOT NULL, DEFAULT now() |
| updated_at | TIMESTAMPTZ | NOT NULL, DEFAULT now() |

## platform-document (Flyway) (7 tables)

### `doc_file_metadata`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| original_name | VARCHAR(255) | NOT NULL |
| source_type | VARCHAR(30) |  |
| ref_id | VARCHAR(36) |  |
| file_ref | VARCHAR(36) | NOT NULL |
| tenant_id | BIGINT | NOT NULL |
| create_by | VARCHAR(36) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| update_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| deleted | INTEGER | DEFAULT 0 |

### `doc_template`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| template_code | VARCHAR(100) | NOT NULL |
| template_name | VARCHAR(255) | NOT NULL |
| template_type | VARCHAR(50) |  |
| category | VARCHAR(50) |  |
| file_format | VARCHAR(20) |  |
| status | VARCHAR(20) | DEFAULT 'DRAFT' |
| current_version | INTEGER | DEFAULT 1 |
| description | VARCHAR(500) |  |
| tenant_id | BIGINT | NOT NULL |
| created_by | VARCHAR(36) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| update_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| deleted | INTEGER | DEFAULT 0 |

### `doc_template_version`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| template_id | VARCHAR(36) | NOT NULL |
| version | INTEGER | NOT NULL |
| file_id | VARCHAR(36) |  |
| schema_id | VARCHAR(36) |  |
| status | VARCHAR(20) | DEFAULT 'DRAFT' |
| created_by | VARCHAR(36) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| published_at | TIMESTAMP |  |
| tenant_id | BIGINT | NOT NULL |

### `doc_template_schema`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| template_id | VARCHAR(36) | NOT NULL |
| schema_code | VARCHAR(100) |  |
| name | VARCHAR(255) |  |
| description | VARCHAR(500) |  |
| variables | TEXT |  |
| status | VARCHAR(20) | DEFAULT 'DRAFT' |
| tenant_id | BIGINT | NOT NULL |
| created_by | VARCHAR(36) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `doc_document`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| doc_code | VARCHAR(100) | NOT NULL |
| doc_name | VARCHAR(255) | NOT NULL |
| template_id | VARCHAR(36) |  |
| template_version | INTEGER |  |
| current_version | INTEGER | DEFAULT 1 |
| status | VARCHAR(20) | DEFAULT 'GENERATED' |
| business_type | VARCHAR(50) |  |
| business_id | VARCHAR(100) |  |
| tenant_id | BIGINT | NOT NULL |
| created_by | VARCHAR(36) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| update_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| deleted | INTEGER | DEFAULT 0 |

### `doc_document_version`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| document_id | VARCHAR(36) | NOT NULL |
| version | INTEGER | NOT NULL |
| file_id | VARCHAR(36) |  |
| render_params_checksum | VARCHAR(64) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| tenant_id | BIGINT | NOT NULL |

### `doc_document_audit`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| document_id | VARCHAR(36) | NOT NULL |
| operation | VARCHAR(30) | NOT NULL |
| operator_id | VARCHAR(36) |  |
| operator_name | VARCHAR(100) |  |
| ip | VARCHAR(64) |  |
| user_agent | VARCHAR(255) |  |
| before_version | INTEGER |  |
| after_version | INTEGER |  |
| trace_id | VARCHAR(64) |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| tenant_id | BIGINT | NOT NULL |

## platform-file (Flyway) (3 tables)

### `sys_file_metadata`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| original_name | VARCHAR(255) | NOT NULL |
| storage_key | VARCHAR(500) | NOT NULL |
| content_type | VARCHAR(100) |  |
| file_size | BIGINT |  |
| storage_engine | VARCHAR(50) | NOT NULL |
| md5 | VARCHAR(32) |  |
| version | INTEGER | DEFAULT 1 |
| biz_type | VARCHAR(50) |  |
| biz_id | VARCHAR(100) |  |
| status | VARCHAR(20) | DEFAULT 'NORMAL' |
| ref_count | INTEGER | DEFAULT 1 |
| tenant_id | BIGINT | NOT NULL |
| create_by | BIGINT |  |
| update_by | BIGINT |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| update_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| deleted | INTEGER | DEFAULT 0 |

### `sys_file_version`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| file_id | VARCHAR(36) | NOT NULL |
| version | INTEGER | NOT NULL |
| storage_key | VARCHAR(500) | NOT NULL |
| file_size | BIGINT |  |
| md5 | VARCHAR(32) |  |
| create_by | BIGINT |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| tenant_id | BIGINT | NOT NULL |

### `sys_upload_task`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| file_name | VARCHAR(255) | NOT NULL |
| file_size | BIGINT | NOT NULL |
| md5 | VARCHAR(32) |  |
| storage_key | VARCHAR(500) |  |
| total_parts | INTEGER |  |
| completed_parts | INTEGER | DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| upload_id | VARCHAR(100) |  |
| tenant_id | BIGINT | NOT NULL |
| create_by | BIGINT |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| update_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| deleted | INTEGER | DEFAULT 0 |
| lock_version | INTEGER | DEFAULT 0 |

## platform-inventory (Flyway) (6 tables)

### `inv_stocktake`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| stocktake_no | VARCHAR(64) | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| location_code | VARCHAR(64) |  |
| status | VARCHAR(16) | NOT NULL, DEFAULT 'DRAFT' |
| snapshot_at | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| item_count | INT | NOT NULL, DEFAULT 0 |
| diff_count | INT | NOT NULL, DEFAULT 0 |
| diff_quantity | BIGINT | NOT NULL, DEFAULT 0 |
| remark | TEXT |  |
| created_by | UUID |  |
| submitted_by | UUID |  |
| approved_by | UUID |  |
| posted_by | UUID |  |
| submit_time | TIMESTAMP |  |
| approve_time | TIMESTAMP |  |
| post_time | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `inv_stocktake_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| stocktake_id | UUID | NOT NULL |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| location_code | VARCHAR(64) |  |
| book_total | INT | NOT NULL, DEFAULT 0 |
| book_available | INT | NOT NULL, DEFAULT 0 |
| book_locked | INT | NOT NULL, DEFAULT 0 |
| counted_quantity | INT |  |
| diff_quantity | INT |  |
| remark | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `inv_replenishment_policy`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| abc_class | VARCHAR(1) | NOT NULL, DEFAULT 'C' |
| service_level | NUMERIC(5,4) | NOT NULL, DEFAULT 0.9500 |
| lead_time_days | INT | NOT NULL, DEFAULT 7 |
| review_period_days | INT | NOT NULL, DEFAULT 7 |
| safety_days | NUMERIC(8,2) | NOT NULL, DEFAULT 3 |
| min_order_qty | INT | NOT NULL, DEFAULT 1 |
| pack_multiple | INT | NOT NULL, DEFAULT 1 |
| supplier_id | UUID |  |
| manual_override | BOOLEAN | NOT NULL, DEFAULT FALSE |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| remark | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `inv_demand_forecast`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| forecast_date | DATE | NOT NULL |
| daily_demand | NUMERIC(18,4) | NOT NULL |
| demand_std_dev | NUMERIC(18,4) | NOT NULL, DEFAULT 0 |
| mape | NUMERIC(6,4) |  |
| method | VARCHAR(32) | NOT NULL |
| confidence | VARCHAR(16) | NOT NULL, DEFAULT 'NORMAL' |
| sample_days | INT | NOT NULL, DEFAULT 0 |
| version | INT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `inv_replenishment_suggestion`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| suggestion_no | VARCHAR(64) | NOT NULL |
| warehouse_id | UUID |  |
| period | VARCHAR(32) | NOT NULL |
| status | VARCHAR(16) | NOT NULL, DEFAULT 'DRAFT' |
| business_key | VARCHAR(128) | NOT NULL |
| item_count | INT | NOT NULL, DEFAULT 0 |
| total_suggested_qty | BIGINT | NOT NULL, DEFAULT 0 |
| total_adopted_qty | BIGINT | NOT NULL, DEFAULT 0 |
| pur_plan_id | UUID |  |
| pur_plan_no | VARCHAR(128) |  |
| convert_error | TEXT |  |
| reject_reason | TEXT |  |
| remark | TEXT |  |
| created_by | UUID |  |
| adopted_by | UUID |  |
| adopted_at | TIMESTAMP |  |
| converted_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `inv_replenishment_suggestion_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| suggestion_id | UUID | NOT NULL |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| available_stock | INT | NOT NULL, DEFAULT 0 |
| in_transit_qty | INT | NOT NULL, DEFAULT 0 |
| reorder_point | NUMERIC(18,4) | NOT NULL, DEFAULT 0 |
| safety_stock | NUMERIC(18,4) | NOT NULL, DEFAULT 0 |
| target_stock | NUMERIC(18,4) | NOT NULL, DEFAULT 0 |
| suggested_qty | INT | NOT NULL |
| adopted_qty | INT |  |
| supplier_id | UUID |  |
| flags | VARCHAR(128) |  |
| reason_snapshot | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

## platform-message (Flyway) (2 tables)

### `sys_event_outbox`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| event_type | VARCHAR(100) | NOT NULL |
| aggregate_type | VARCHAR(100) | NOT NULL |
| aggregate_id | VARCHAR(36) | NOT NULL |
| payload | TEXT | NOT NULL |
| retry_count | INTEGER | DEFAULT 0 |
| max_retries | INTEGER | DEFAULT 3 |
| status | VARCHAR(20) | NOT NULL, DEFAULT 'PENDING' |
| error_message | TEXT |  |
| tenant_id | BIGINT | NOT NULL |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| published_at | TIMESTAMP |  |
| next_retry_at | TIMESTAMP |  |

### `sys_event_dlq`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| original_event_id | VARCHAR(36) | NOT NULL |
| event_type | VARCHAR(100) | NOT NULL |
| aggregate_type | VARCHAR(100) | NOT NULL |
| aggregate_id | VARCHAR(36) | NOT NULL |
| payload | TEXT | NOT NULL |
| error_message | TEXT |  |
| error_stack | TEXT |  |
| retry_count | INTEGER | DEFAULT 0 |
| tenant_id | BIGINT | NOT NULL |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| resolved | BOOLEAN | DEFAULT FALSE |
| resolved_at | TIMESTAMP |  |

## platform-notify (Flyway) (1 tables)

### `sys_user_notification`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| user_id | UUID |  |
| title | VARCHAR(256) | NOT NULL |
| content | TEXT |  |
| type | VARCHAR(32) | NOT NULL |
| is_read | BOOLEAN | NOT NULL, DEFAULT FALSE |
| link | VARCHAR(512) |  |
| read_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

## platform-product (Flyway) (1 tables)

### `prod_outbox`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK |
| tenant_id | UUID | NOT NULL |
| aggregate_id | VARCHAR(64) | NOT NULL |
| event_type | VARCHAR(32) | NOT NULL |
| payload | JSONB | NOT NULL |
| created_at | TIMESTAMPTZ | NOT NULL, DEFAULT now() |
| published_at | TIMESTAMPTZ |  |
| retry_count | INTEGER | NOT NULL, DEFAULT 0 |

## platform-system (Flyway) (3 tables)

### `sys_config`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK |
| tenant_id | UUID |  |
| config_key | VARCHAR(128) | NOT NULL |
| config_value | TEXT |  |
| value_type | VARCHAR(16) | NOT NULL, DEFAULT 'STRING' |
| description | VARCHAR(255) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| update_by | UUID |  |

### `sys_user_password_history`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK |
| tenant_id | UUID | NOT NULL |
| user_id | UUID | NOT NULL |
| password_hash | VARCHAR(256) | NOT NULL |
| change_type | VARCHAR(16) | NOT NULL |
| create_by | UUID |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `sys_user_recovery_code`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK |
| tenant_id | UUID | NOT NULL |
| user_id | UUID | NOT NULL |
| code_hash | CHAR(64) | NOT NULL |
| used | BOOLEAN | NOT NULL, DEFAULT FALSE |
| used_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

## platform-tenant (Flyway) (1 tables)

### `tenant_platform_fee`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| billing_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| package_id | UUID |  |
| package_name | VARCHAR(128) |  |
| base_fee | DECIMAL(12, 2) | NOT NULL, DEFAULT 0 |
| storage_fee | DECIMAL(12, 2) | NOT NULL, DEFAULT 0 |
| api_fee | DECIMAL(12, 2) | NOT NULL, DEFAULT 0 |
| total_fee | DECIMAL(12, 2) | NOT NULL, DEFAULT 0 |
| discount_amount | DECIMAL(12, 2) | NOT NULL, DEFAULT 0 |
| final_fee | DECIMAL(12, 2) | NOT NULL, DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| paid_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

## scm-supplier (Flyway) (6 tables)

### `sup_supplier_contact`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| supplier_id | UUID | NOT NULL |
| contact_name | VARCHAR(128) | NOT NULL |
| contact_title | VARCHAR(128) |  |
| contact_role | VARCHAR(32) | NOT NULL, DEFAULT 'OTHER' |
| contact_phone | VARCHAR(32) |  |
| contact_email | VARCHAR(128) |  |
| contact_address | TEXT |  |
| is_primary | BOOLEAN | NOT NULL, DEFAULT FALSE |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | VARCHAR(64) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | VARCHAR(64) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `sup_supplier_bank_account`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| supplier_id | UUID | NOT NULL |
| bank_name | VARCHAR(128) | NOT NULL |
| bank_branch | VARCHAR(256) |  |
| bank_account | VARCHAR(64) | NOT NULL |
| account_name | VARCHAR(128) | NOT NULL |
| currency | VARCHAR(3) | NOT NULL, DEFAULT 'CNY' |
| swift_code | VARCHAR(32) |  |
| is_default | BOOLEAN | NOT NULL, DEFAULT FALSE |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | VARCHAR(64) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | VARCHAR(64) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `sup_supplier_certificate`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| supplier_id | UUID | NOT NULL |
| certificate_type | VARCHAR(64) | NOT NULL |
| certificate_name | VARCHAR(256) | NOT NULL |
| certificate_no | VARCHAR(128) |  |
| issuing_authority | VARCHAR(256) |  |
| valid_from | DATE |  |
| valid_to | DATE |  |
| file_url | VARCHAR(512) |  |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| verified_by | VARCHAR(64) |  |
| verified_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | VARCHAR(64) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | VARCHAR(64) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `sup_supplier_category`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| category_code | VARCHAR(64) | NOT NULL |
| category_name | VARCHAR(128) | NOT NULL |
| parent_id | UUID |  |
| level | INT | NOT NULL, DEFAULT 1 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | VARCHAR(64) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | VARCHAR(64) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `sup_supplier_category_rel`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| supplier_id | UUID | NOT NULL |
| category_id | UUID | NOT NULL |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

### `sup_supplier_change_log`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| supplier_id | UUID | NOT NULL |
| change_type | VARCHAR(32) | NOT NULL |
| change_content | TEXT |  |
| reason | VARCHAR(512) |  |
| operator_id | VARCHAR(64) |  |
| operator_name | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## ecom-analytics (Flyway) (7 tables)

### `analytics_metric`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| metric_code | VARCHAR(64) | NOT NULL |
| metric_name | VARCHAR(128) | NOT NULL |
| description | TEXT |  |
| metric_type | VARCHAR(32) | NOT NULL, DEFAULT 'BASE' |
| data_type | VARCHAR(32) | NOT NULL, DEFAULT 'DECIMAL' |
| agg_func | VARCHAR(32) |  |
| expr | TEXT |  |
| unit | VARCHAR(32) |  |
| format | VARCHAR(64) |  |
| visible | BOOLEAN | NOT NULL, DEFAULT TRUE |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `analytics_dimension`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| dim_code | VARCHAR(64) | NOT NULL |
| dim_name | VARCHAR(128) | NOT NULL |
| description | TEXT |  |
| dim_type | VARCHAR(32) | NOT NULL, DEFAULT 'CATEGORICAL' |
| data_type | VARCHAR(32) | NOT NULL, DEFAULT 'VARCHAR' |
| parent_dim_id | UUID |  |
| hierarchy_level | SMALLINT | NOT NULL, DEFAULT 1 |
| is_required | BOOLEAN | NOT NULL, DEFAULT FALSE |
| dict_code | VARCHAR(64) |  |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `analytics_dataset`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| dataset_code | VARCHAR(64) | NOT NULL |
| dataset_name | VARCHAR(128) | NOT NULL |
| description | TEXT |  |
| dataset_type | VARCHAR(32) | NOT NULL, DEFAULT 'WIDE_TABLE' |
| source_type | VARCHAR(32) | NOT NULL, DEFAULT 'CLICKHOUSE' |
| source_table | VARCHAR(128) |  |
| source_config | JSONB | DEFAULT '{}' |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `analytics_dataset_field`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| dataset_id | UUID | NOT NULL |
| field_code | VARCHAR(64) | NOT NULL |
| field_name | VARCHAR(128) | NOT NULL |
| description | TEXT |  |
| field_type | VARCHAR(32) | NOT NULL, DEFAULT 'DIMENSION' |
| data_type | VARCHAR(32) | NOT NULL, DEFAULT 'VARCHAR' |
| metric_id | UUID |  |
| dimension_id | UUID |  |
| expr | TEXT |  |
| is_partition_key | BOOLEAN | NOT NULL, DEFAULT FALSE |
| is_hidden | BOOLEAN | NOT NULL, DEFAULT FALSE |
| is_required | BOOLEAN | NOT NULL, DEFAULT FALSE |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| default_value | TEXT |  |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `analytics_lineage_edge`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| upstream_node | VARCHAR(160) | NOT NULL |
| downstream_node | VARCHAR(160) | NOT NULL |
| edge_type | VARCHAR(32) | NOT NULL, DEFAULT 'TABLE' |
| job_name | VARCHAR(128) |  |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `analytics_quality_rule`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| rule_code | VARCHAR(64) | NOT NULL |
| rule_name | VARCHAR(128) | NOT NULL |
| description | TEXT |  |
| dataset_code | VARCHAR(64) | NOT NULL |
| rule_type | VARCHAR(32) | NOT NULL, UNIQUE |
| target_field | VARCHAR(64) | NOT NULL |
| config | JSONB | NOT NULL, DEFAULT '{}'::jsonb |
| severity | VARCHAR(16) | NOT NULL, DEFAULT 'MEDIUM' |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `analytics_quality_result`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| rule_id | UUID | NOT NULL |
| rule_code | VARCHAR(64) | NOT NULL |
| dataset_code | VARCHAR(64) | NOT NULL |
| passed | BOOLEAN | NOT NULL |
| metric_value | DECIMAL(18, 4) |  |
| message | TEXT |  |
| create_time | TIMESTAMPTZ | NOT NULL, DEFAULT NOW() |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

## ecom-fulfillment (Flyway) (8 tables)

### `ful_fulfillment_order`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| fulfillment_no | VARCHAR(64) | NOT NULL, UNIQUE |
| order_no | VARCHAR(64) | NOT NULL |
| user_id | VARCHAR(64) |  |
| status | SMALLINT | DEFAULT 1 |
| fulfillment_type | VARCHAR(32) |  |
| warehouse_id | BIGINT |  |
| shipping_method | VARCHAR(32) |  |
| receiver_name | VARCHAR(64) |  |
| receiver_phone | VARCHAR(20) |  |
| receiver_address | VARCHAR(512) |  |
| total_items | INT |  |
| total_weight | DECIMAL(10,2) |  |
| shipping_fee | DECIMAL(10,2) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_fulfillment_item`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| fulfillment_no | VARCHAR(64) | NOT NULL |
| order_item_id | BIGINT |  |
| sku_id | BIGINT | NOT NULL |
| product_name | VARCHAR(256) |  |
| quantity | INT | NOT NULL |
| picked_quantity | INT | DEFAULT 0 |
| packed_quantity | INT | DEFAULT 0 |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_3pl_config`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| provider_name | VARCHAR(64) | NOT NULL |
| provider_type | VARCHAR(32) |  |
| api_url | VARCHAR(256) |  |
| api_key | VARCHAR(128) |  |
| api_secret | VARCHAR(256) |  |
| supported_services | JSONB |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_3pl_order`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| fulfillment_no | VARCHAR(64) | NOT NULL |
| provider_id | BIGINT |  |
| provider_order_no | VARCHAR(64) |  |
| service_type | VARCHAR(32) |  |
| estimated_fee | DECIMAL(10,2) |  |
| actual_fee | DECIMAL(10,2) |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_tracking`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| fulfillment_no | VARCHAR(64) | NOT NULL |
| tracking_no | VARCHAR(64) |  |
| carrier | VARCHAR(32) |  |
| status | VARCHAR(32) |  |
| location | VARCHAR(128) |  |
| description | VARCHAR(256) |  |
| event_time | TIMESTAMP |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_dropship_config`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| supplier_id | BIGINT | NOT NULL |
| product_id | BIGINT | NOT NULL |
| min_quantity | INT |  |
| lead_time | INT |  |
| shipping_method | VARCHAR(32) |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_dropship_order`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| fulfillment_no | VARCHAR(64) | NOT NULL |
| supplier_id | BIGINT |  |
| supplier_order_no | VARCHAR(64) |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `ful_routing_rule`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| rule_name | VARCHAR(128) |  |
| rule_type | VARCHAR(32) |  |
| conditions_json | JSONB |  |
| priority | INT | DEFAULT 0 |
| warehouse_id | BIGINT |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

## ecom-live (Flyway) (6 tables)

### `live_room`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| tenant_id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| room_no | VARCHAR(64) | NOT NULL |
| title | VARCHAR(256) | NOT NULL |
| cover_url | VARCHAR(512) |  |
| description | TEXT |  |
| anchor_id | VARCHAR(64) | NOT NULL |
| anchor_name | VARCHAR(64) |  |
| status | VARCHAR(16) | NOT NULL, DEFAULT 'PENDING' |
| scheduled_start_at | TIMESTAMP |  |
| started_at | TIMESTAMP |  |
| ended_at | TIMESTAMP |  |
| viewer_count | INT | NOT NULL, DEFAULT 0 |
| peak_viewer_count | INT | NOT NULL, DEFAULT 0 |
| tip_total_amount | DECIMAL(14, 2) | NOT NULL, DEFAULT 0.00 |
| tip_count | INT | NOT NULL, DEFAULT 0 |
| rating_avg | DECIMAL(3, 2) | NOT NULL, DEFAULT 0.00 |
| review_count | INT | NOT NULL, DEFAULT 0 |
| replay_url | VARCHAR(512) |  |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `live_product`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| tenant_id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| room_id | BIGINT | NOT NULL |
| product_id | BIGINT | NOT NULL |
| sku_id | BIGINT |  |
| product_name | VARCHAR(256) | NOT NULL |
| sku_name | VARCHAR(256) |  |
| image_url | VARCHAR(512) |  |
| price | DECIMAL(14, 2) | NOT NULL |
| original_price | DECIMAL(14, 2) |  |
| stock | INT | NOT NULL, DEFAULT 0 |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| status | VARCHAR(16) | NOT NULL, DEFAULT 'ON_SHELF' |
| pinned | BOOLEAN | NOT NULL, DEFAULT FALSE |
| click_count | BIGINT | NOT NULL, DEFAULT 0 |
| sold_count | INT | NOT NULL, DEFAULT 0 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `live_gift`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| tenant_id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| name | VARCHAR(64) | NOT NULL |
| icon_url | VARCHAR(512) |  |
| price | DECIMAL(14, 2) | NOT NULL |
| currency | VARCHAR(8) | NOT NULL, DEFAULT 'CNY' |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `live_tip`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| tenant_id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| tip_no | VARCHAR(64) | NOT NULL |
| room_id | BIGINT | NOT NULL |
| gift_id | BIGINT |  |
| gift_name | VARCHAR(64) |  |
| user_id | VARCHAR(64) | NOT NULL |
| quantity | INT | NOT NULL, DEFAULT 1 |
| amount | DECIMAL(14, 2) | NOT NULL |
| status | VARCHAR(16) | NOT NULL, DEFAULT 'PENDING' |
| payment_no | VARCHAR(64) |  |
| payment_channel | VARCHAR(32) |  |
| transaction_id | VARCHAR(128) |  |
| idempotency_key | VARCHAR(64) |  |
| message | VARCHAR(255) |  |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| paid_at | TIMESTAMP |  |

### `live_review`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| tenant_id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| room_id | BIGINT | NOT NULL |
| user_id | VARCHAR(64) | NOT NULL |
| order_no | VARCHAR(64) |  |
| product_id | BIGINT |  |
| rating | SMALLINT | NOT NULL |
| content | TEXT |  |
| images_json | JSONB |  |
| is_anonymous | BOOLEAN | NOT NULL, DEFAULT FALSE |
| status | VARCHAR(16) | NOT NULL, DEFAULT 'PENDING' |
| reject_reason | VARCHAR(255) |  |
| reply_content | TEXT |  |
| replied_at | TIMESTAMP |  |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `live_message`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| tenant_id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| room_id | BIGINT | NOT NULL |
| user_id | VARCHAR(64) |  |
| nickname | VARCHAR(64) |  |
| content | VARCHAR(500) | NOT NULL |
| type | VARCHAR(16) | NOT NULL, DEFAULT 'CHAT' |
| product_id | BIGINT |  |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

## ecom-mall (Flyway) (8 tables)

### `mall_cart`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| sku_id | BIGINT | NOT NULL |
| product_id | BIGINT | NOT NULL |
| quantity | INT | NOT NULL, DEFAULT 1 |
| selected | BOOLEAN | DEFAULT TRUE |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_seller`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| seller_name | VARCHAR(128) | NOT NULL |
| seller_type | VARCHAR(32) |  |
| contact_name | VARCHAR(64) |  |
| contact_phone | VARCHAR(20) |  |
| license_no | VARCHAR(64) |  |
| license_image | VARCHAR(256) |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_seller_shop`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| seller_id | BIGINT | NOT NULL |
| shop_name | VARCHAR(128) | NOT NULL |
| shop_logo | VARCHAR(256) |  |
| shop_description | TEXT |  |
| category_ids | JSONB |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_product_display`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| product_id | BIGINT | NOT NULL |
| seller_id | BIGINT |  |
| title | VARCHAR(256) | NOT NULL |
| subtitle | VARCHAR(512) |  |
| main_image | VARCHAR(256) |  |
| images_json | JSONB |  |
| price_range | VARCHAR(64) |  |
| sales_count | INT | DEFAULT 0 |
| review_count | INT | DEFAULT 0 |
| rating | DECIMAL(3,2) | DEFAULT 5.00 |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_review`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| product_id | BIGINT | NOT NULL |
| sku_id | BIGINT |  |
| order_no | VARCHAR(64) |  |
| rating | SMALLINT | NOT NULL |
| content | TEXT |  |
| images_json | JSONB |  |
| is_anonymous | BOOLEAN | DEFAULT FALSE |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_review_reply`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| review_id | BIGINT | NOT NULL |
| seller_id | BIGINT | NOT NULL |
| content | TEXT | NOT NULL |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_browsing_history`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| product_id | BIGINT | NOT NULL |
| category_id | BIGINT |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mall_favorite`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| product_id | BIGINT | NOT NULL |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

## ecom-member (Flyway) (6 tables)

### `mem_member`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL, UNIQUE |
| member_no | VARCHAR(32) | NOT NULL, UNIQUE |
| nickname | VARCHAR(64) |  |
| avatar | VARCHAR(256) |  |
| gender | SMALLINT | DEFAULT 0 |
| birthday | DATE |  |
| member_level | INT | DEFAULT 1 |
| points | INT | DEFAULT 0 |
| total_spent | DECIMAL(12,2) | DEFAULT 0 |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mem_member_level`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| level_code | VARCHAR(32) | NOT NULL, UNIQUE |
| level_name | VARCHAR(64) | NOT NULL |
| min_points | INT | NOT NULL |
| discount_rate | DECIMAL(3,2) | DEFAULT 1.00 |
| privileges_json | JSONB |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mem_member_address`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| receiver_name | VARCHAR(64) | NOT NULL |
| phone | VARCHAR(20) | NOT NULL |
| province | VARCHAR(32) | NOT NULL |
| city | VARCHAR(32) | NOT NULL |
| district | VARCHAR(32) | NOT NULL |
| detail_address | VARCHAR(256) | NOT NULL |
| is_default | BOOLEAN | DEFAULT FALSE |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mem_member_points_log`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| points | INT | NOT NULL |
| type | VARCHAR(32) | NOT NULL |
| source | VARCHAR(64) |  |
| order_no | VARCHAR(64) |  |
| description | VARCHAR(256) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `mem_third_party_binding`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| platform | VARCHAR(32) | NOT NULL |
| open_id | VARCHAR(128) | NOT NULL |
| union_id | VARCHAR(128) |  |
| nickname | VARCHAR(64) |  |
| avatar | VARCHAR(256) |  |
| binding_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| status | SMALLINT | DEFAULT 1 |

### `mem_member_tag`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) | NOT NULL |
| tag_name | VARCHAR(64) | NOT NULL |
| tag_type | VARCHAR(32) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

## ecom-order-center (Flyway) (7 tables)

### `oc_order`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT |  |
| order_no | VARCHAR(64) | NOT NULL |
| parent_order_no | VARCHAR(64) |  |
| channel | VARCHAR(32) |  |
| order_type | VARCHAR(32) |  |
| user_id | VARCHAR(64) | NOT NULL |
| seller_id | BIGINT |  |
| status | SMALLINT | DEFAULT 1 |
| total_amount | DECIMAL(12,2) |  |
| discount_amount | DECIMAL(12,2) |  |
| payable_amount | DECIMAL(12,2) |  |
| paid_amount | DECIMAL(12,2) |  |
| shipping_fee | DECIMAL(10,2) |  |
| receiver_name | VARCHAR(64) |  |
| receiver_phone | VARCHAR(20) |  |
| receiver_address | VARCHAR(512) |  |
| remark | VARCHAR(512) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `oc_order_item`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| order_no | VARCHAR(64) | NOT NULL |
| product_id | BIGINT | NOT NULL |
| sku_id | BIGINT | NOT NULL |
| product_name | VARCHAR(256) |  |
| sku_name | VARCHAR(256) |  |
| price | DECIMAL(10,2) |  |
| quantity | INT |  |
| discount_amount | DECIMAL(10,2) |  |
| payable_amount | DECIMAL(10,2) |  |
| seller_id | BIGINT |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `oc_order_payment`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| order_no | VARCHAR(64) | NOT NULL |
| payment_no | VARCHAR(64) |  |
| payment_method | VARCHAR(32) |  |
| amount | DECIMAL(12,2) |  |
| status | SMALLINT | DEFAULT 1 |
| paid_at | TIMESTAMP |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `oc_order_logistics`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| order_no | VARCHAR(64) | NOT NULL |
| logistics_no | VARCHAR(64) |  |
| carrier | VARCHAR(32) |  |
| tracking_no | VARCHAR(64) |  |
| status | SMALLINT | DEFAULT 1 |
| shipped_at | TIMESTAMP |  |
| delivered_at | TIMESTAMP |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `oc_order_state_history`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| order_no | VARCHAR(64) | NOT NULL |
| from_state | VARCHAR(32) |  |
| to_state | VARCHAR(32) | NOT NULL |
| operator | VARCHAR(64) |  |
| reason | VARCHAR(256) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `oc_order_event`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| event_id | VARCHAR(64) | NOT NULL, UNIQUE |
| order_no | VARCHAR(64) | NOT NULL |
| event_type | VARCHAR(64) | NOT NULL |
| event_data_json | JSONB |  |
| version | INT |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `oc_order_split`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| parent_order_no | VARCHAR(64) | NOT NULL |
| child_order_no | VARCHAR(64) | NOT NULL |
| split_type | VARCHAR(32) |  |
| split_reason | VARCHAR(256) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

## ecom-payment (Flyway) (4 tables)

### `pay_payment_order`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| payment_no | VARCHAR(64) | NOT NULL, UNIQUE |
| order_no | VARCHAR(64) | NOT NULL |
| user_id | VARCHAR(64) | NOT NULL |
| amount | DECIMAL(12,2) | NOT NULL |
| currency | VARCHAR(3) | DEFAULT 'CNY' |
| payment_method | VARCHAR(32) |  |
| payment_channel | VARCHAR(32) |  |
| status | SMALLINT | DEFAULT 1 |
| paid_at | TIMESTAMP |  |
| callback_url | VARCHAR(256) |  |
| notify_url | VARCHAR(256) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pay_channel_config`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| channel_name | VARCHAR(32) | NOT NULL |
| channel_type | VARCHAR(32) |  |
| app_id | VARCHAR(128) |  |
| app_secret | VARCHAR(256) |  |
| merchant_id | VARCHAR(64) |  |
| private_key | TEXT |  |
| public_key | TEXT |  |
| callback_url | VARCHAR(256) |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pay_refund`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| refund_no | VARCHAR(64) | NOT NULL, UNIQUE |
| payment_no | VARCHAR(64) | NOT NULL |
| order_no | VARCHAR(64) | NOT NULL |
| user_id | VARCHAR(64) | NOT NULL |
| refund_amount | DECIMAL(12,2) | NOT NULL |
| refund_reason | VARCHAR(256) |  |
| status | SMALLINT | DEFAULT 1 |
| refunded_at | TIMESTAMP |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pay_reconciliation`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| recon_date | DATE | NOT NULL |
| channel | VARCHAR(32) | NOT NULL |
| total_count | INT |  |
| total_amount | DECIMAL(14,2) |  |
| success_count | INT |  |
| success_amount | DECIMAL(14,2) |  |
| diff_count | INT |  |
| diff_amount | DECIMAL(14,2) |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

## ecom-promotion (Flyway) (12 tables)

### `pro_activity`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| activity_name | VARCHAR(128) | NOT NULL |
| activity_type | VARCHAR(32) | NOT NULL |
| start_time | TIMESTAMP | NOT NULL |
| end_time | TIMESTAMP | NOT NULL |
| status | SMALLINT | DEFAULT 1 |
| rules_json | JSONB |  |
| applicable_scope | VARCHAR(32) |  |
| created_by | VARCHAR(64) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_coupon_template`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| template_name | VARCHAR(128) | NOT NULL |
| coupon_type | VARCHAR(32) | NOT NULL |
| discount_value | DECIMAL(10,2) |  |
| min_amount | DECIMAL(10,2) |  |
| max_discount | DECIMAL(10,2) |  |
| total_count | INT |  |
| issued_count | INT | DEFAULT 0 |
| start_time | TIMESTAMP |  |
| end_time | TIMESTAMP |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_coupon`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| template_id | BIGINT | NOT NULL |
| user_id | VARCHAR(64) | NOT NULL |
| coupon_code | VARCHAR(64) | NOT NULL, UNIQUE |
| status | SMALLINT | DEFAULT 1 |
| used_at | TIMESTAMP |  |
| order_no | VARCHAR(64) |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_flash_sale`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| activity_id | BIGINT |  |
| product_id | BIGINT | NOT NULL |
| sku_id | BIGINT | NOT NULL |
| original_price | DECIMAL(10,2) |  |
| flash_price | DECIMAL(10,2) | NOT NULL |
| flash_stock | INT | NOT NULL |
| sold_count | INT | DEFAULT 0 |
| start_time | TIMESTAMP | NOT NULL |
| end_time | TIMESTAMP | NOT NULL |
| status | SMALLINT | DEFAULT 1 |

### `pro_group_buy`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| activity_id | BIGINT |  |
| product_id | BIGINT | NOT NULL |
| sku_id | BIGINT | NOT NULL |
| group_price | DECIMAL(10,2) | NOT NULL |
| group_size | INT | NOT NULL |
| current_size | INT | DEFAULT 0 |
| expire_time | TIMESTAMP |  |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_group_buy_member`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| group_buy_id | BIGINT | NOT NULL |
| user_id | VARCHAR(64) | NOT NULL |
| is_leader | BOOLEAN | DEFAULT FALSE |
| joined_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_bundle`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| bundle_name | VARCHAR(128) |  |
| bundle_type | VARCHAR(32) |  |
| discount_type | VARCHAR(32) |  |
| discount_value | DECIMAL(10,2) |  |
| min_quantity | INT | DEFAULT 2 |
| status | SMALLINT | DEFAULT 1 |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_bundle_item`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| bundle_id | BIGINT | NOT NULL |
| product_id | BIGINT | NOT NULL |
| sku_id | BIGINT |  |
| quantity | INT | DEFAULT 1 |
| is_required | BOOLEAN | DEFAULT TRUE |

### `pro_tiered_pricing`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| activity_id | BIGINT |  |
| product_id | BIGINT | NOT NULL |
| min_quantity | INT | NOT NULL |
| max_quantity | INT |  |
| unit_price | DECIMAL(10,2) |  |
| discount_rate | DECIMAL(3,2) |  |

### `pro_recommendation_log`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| user_id | VARCHAR(64) |  |
| product_id | BIGINT |  |
| recommendation_type | VARCHAR(32) |  |
| score | DECIMAL(5,4) |  |
| position | INT |  |
| clicked | BOOLEAN | DEFAULT FALSE |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_ab_test`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| test_name | VARCHAR(128) |  |
| test_type | VARCHAR(32) |  |
| variants_json | JSONB |  |
| traffic_split | JSONB |  |
| status | SMALLINT | DEFAULT 1 |
| start_time | TIMESTAMP |  |
| end_time | TIMESTAMP |  |
| created_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

### `pro_ab_test_assignment`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGINT | PK |
| test_id | BIGINT | NOT NULL |
| user_id | VARCHAR(64) | NOT NULL |
| variant | VARCHAR(32) |  |
| assigned_at | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |

## db_user (3 tables)

### `sys_user`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| username | VARCHAR(64) | NOT NULL, UNIQUE |
| password | VARCHAR(256) | NOT NULL |
| real_name | VARCHAR(64) |  |
| id_card | VARCHAR(256) |  |
| email | VARCHAR(128) |  |
| phone | VARCHAR(32) |  |
| avatar | VARCHAR(512) |  |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| dept_id | UUID |  |
| user_level | SMALLINT | NOT NULL, DEFAULT 1 |
| account_type | SMALLINT | NOT NULL, DEFAULT 1 |
| login_attempts | SMALLINT | NOT NULL, DEFAULT 0 |
| locked_until | TIMESTAMP |  |
| password_expire_time | TIMESTAMP |  |
| force_change_password | BOOLEAN | NOT NULL, DEFAULT FALSE |
| two_factor_enabled | BOOLEAN | NOT NULL, DEFAULT FALSE |
| two_factor_secret | VARCHAR(256) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| last_login_time | TIMESTAMP |  |
| last_login_ip | VARCHAR(45) |  |
| last_password_change_time | TIMESTAMP |  |
| data_scope | VARCHAR(20) | DEFAULT 'SELF' |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration |
| user_type | VARCHAR(20) | via migration |
| department_id | UUID | via migration |

### `sys_user_oauth`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| user_id | UUID | NOT NULL |
| provider | VARCHAR(32) | NOT NULL |
| oauth_openid | VARCHAR(255) | NOT NULL |
| oauth_union_id | VARCHAR(255) |  |
| oauth_email | VARCHAR(128) |  |
| oauth_nickname | VARCHAR(64) |  |
| oauth_avatar | VARCHAR(512) |  |
| access_token | TEXT |  |
| refresh_token | TEXT |  |
| token_expire_time | TIMESTAMP |  |
| raw_user_info | JSONB |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| last_login_time | TIMESTAMP |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `webauthn_credential`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| credential_id | VARCHAR(512) | NOT NULL, UNIQUE |
| user_id | UUID | NOT NULL |
| public_key_pem | TEXT | NOT NULL |
| alg | VARCHAR(64) | NOT NULL |
| sign_count | BIGINT | NOT NULL, DEFAULT 0 |
| device_name | VARCHAR(128) |  |
| aaguid | UUID |  |
| transports | TEXT[] |  |
| is_active | BOOLEAN | NOT NULL, DEFAULT TRUE |
| last_used_at | TIMESTAMP |  |
| created_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| updated_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## db_org (1 tables)

### `sys_dept`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| parent_id | UUID |  |
| dept_code | VARCHAR(64) | NOT NULL, UNIQUE |
| dept_name | VARCHAR(128) | NOT NULL |
| dept_type | SMALLINT | NOT NULL, DEFAULT 1 |
| leader_id | UUID |  |
| phone | VARCHAR(32) |  |
| email | VARCHAR(128) |  |
| isolation_level | SMALLINT | NOT NULL, DEFAULT 1 |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

## db_permission (8 tables)

### `sys_role`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID |  |
| role_code | VARCHAR(64) | NOT NULL |
| role_name | VARCHAR(128) | NOT NULL |
| role_desc | TEXT |  |
| role_level | SMALLINT | NOT NULL, DEFAULT 1 |
| data_scope | SMALLINT | NOT NULL, DEFAULT 5 |
| max_approval_amount | DECIMAL(18, 2) |  |
| business_scope | JSONB |  |
| role_type | VARCHAR(20) | NOT NULL, DEFAULT 'TENANT_ROLE' |
| role_category | VARCHAR(50) | DEFAULT 'BUSINESS' |
| custom_dept_ids | JSONB | DEFAULT '[]' |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `sys_permission`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| parent_id | UUID |  |
| permission_code | VARCHAR(128) | NOT NULL, UNIQUE |
| permission_name | VARCHAR(128) | NOT NULL |
| permission_type | SMALLINT | NOT NULL, DEFAULT 3 |
| route_path | VARCHAR(256) |  |
| component | VARCHAR(256) |  |
| redirect | VARCHAR(256) |  |
| icon | VARCHAR(128) |  |
| api_path | VARCHAR(256) |  |
| http_method | VARCHAR(32) |  |
| permission_level | SMALLINT | NOT NULL, DEFAULT 1 |
| risk_level | SMALLINT | NOT NULL, DEFAULT 1 |
| need_approval | BOOLEAN | NOT NULL, DEFAULT FALSE |
| need_two_factor | BOOLEAN | NOT NULL, DEFAULT FALSE |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| visible | BOOLEAN | NOT NULL, DEFAULT TRUE |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| tenant_id | UUID | via migration |
| permission_scope | VARCHAR(20) | via migration |

### `sys_user_role`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| user_id | UUID | NOT NULL |
| role_id | UUID | NOT NULL |
| effective_time | TIMESTAMP |  |
| expire_time | TIMESTAMP |  |
| approval_status | SMALLINT | NOT NULL, DEFAULT 2 |
| approved_by | UUID |  |
| approved_time | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| tenant_id | UUID | via migration |

### `sys_role_permission`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| role_id | UUID | NOT NULL |
| permission_id | UUID | NOT NULL |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| tenant_id | UUID | via migration |

### `sys_role_dept`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| role_id | UUID | NOT NULL |
| dept_id | UUID | NOT NULL |
| include_children | BOOLEAN | NOT NULL, DEFAULT FALSE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |

### `sys_data_permission_rule`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| rule_name | VARCHAR(100) | NOT NULL |
| rule_code | VARCHAR(64) | NOT NULL, UNIQUE |
| resource_type | VARCHAR(50) | NOT NULL |
| rule_type | SMALLINT | NOT NULL |
| rule_config | JSONB | NOT NULL, DEFAULT '{}' |
| sql_condition | TEXT |  |
| visible_fields | TEXT[] |  |
| editable_fields | TEXT[] |  |
| masked_fields | TEXT[] |  |
| priority | INTEGER | NOT NULL, DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `sys_role_data_rule`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| role_id | UUID | NOT NULL |
| rule_id | UUID | NOT NULL |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |

### `sys_temp_permission`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| user_id | UUID | NOT NULL |
| permission_id | UUID | NOT NULL |
| approval_id | UUID |  |
| effective_time | TIMESTAMP | NOT NULL |
| expire_time | TIMESTAMP | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |

## db_approval (1 tables)

### `sys_permission_approval`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| applicant_id | UUID | NOT NULL |
| approval_type | SMALLINT | NOT NULL |
| target_user_id | UUID |  |
| role_ids | UUID[] |  |
| permission_ids | UUID[] |  |
| effective_time | TIMESTAMP |  |
| expire_time | TIMESTAMP |  |
| apply_reason | TEXT |  |
| business_justification | TEXT |  |
| approval_status | SMALLINT | NOT NULL, DEFAULT 0 |
| current_approver_id | UUID |  |
| approval_chain | JSONB |  |
| approved_by | UUID |  |
| approved_time | TIMESTAMP |  |
| reject_reason | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## db_audit (2 tables)

### `sys_audit_log`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | NOT NULL, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| user_id | UUID |  |
| username | VARCHAR(64) |  |
| real_name | VARCHAR(64) |  |
| dept_id | UUID |  |
| operation_type | VARCHAR(32) | NOT NULL |
| operation_module | VARCHAR(64) |  |
| operation_desc | TEXT |  |
| request_uri | VARCHAR(512) |  |
| request_method | VARCHAR(16) |  |
| request_params | JSONB |  |
| response_data | JSONB |  |
| response_status | SMALLINT |  |
| ip_address | INET |  |
| location | VARCHAR(128) |  |
| user_agent | TEXT |  |
| business_type | VARCHAR(64) |  |
| business_id | VARCHAR(128) |  |
| old_value | JSONB |  |
| new_value | JSONB |  |
| risk_level | SMALLINT | DEFAULT 1 |
| status | SMALLINT | DEFAULT 1 |
| error_msg | TEXT |  |
| execute_time | INTEGER |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| request_nonce | VARCHAR(64) | via migration |

### `sys_sensitive_operation_log`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| user_id | UUID | NOT NULL |
| username | VARCHAR(64) |  |
| operation_type | VARCHAR(50) | NOT NULL |
| operation_module | VARCHAR(64) |  |
| sensitive_data_type | VARCHAR(50) | NOT NULL |
| data_fingerprint | VARCHAR(64) |  |
| affected_count | INTEGER | DEFAULT 0 |
| target_table | VARCHAR(64) |  |
| target_ids | UUID[] |  |
| operation_detail | JSONB |  |
| approval_required | BOOLEAN | NOT NULL, DEFAULT FALSE |
| approval_id | UUID |  |
| risk_score | SMALLINT | DEFAULT 1 |
| ip_address | INET |  |
| user_agent | TEXT |  |
| device_fingerprint | VARCHAR(128) |  |
| location | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## db_notify (3 tables)

### `sys_notification_audit`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| reference_id | VARCHAR(128) |  |
| user_id | UUID |  |
| channel | VARCHAR(32) | NOT NULL |
| status | VARCHAR(32) | NOT NULL |
| subject | VARCHAR(256) |  |
| username | VARCHAR(64) |  |
| email | VARCHAR(128) |  |
| phone | VARCHAR(32) |  |
| template_code | VARCHAR(64) |  |
| content | TEXT |  |
| variables | JSONB |  |
| error_message | TEXT |  |
| retry_count | INTEGER | DEFAULT 0 |
| max_retries | INTEGER | DEFAULT 3 |
| next_retry_time | TIMESTAMP |  |
| sent_at | TIMESTAMP |  |
| created_at | TIMESTAMP | NOT NULL, DEFAULT NOW() |

### `sys_notification_template`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| template_code | VARCHAR(64) | NOT NULL, UNIQUE |
| template_name | VARCHAR(128) | NOT NULL |
| channel | VARCHAR(32) | NOT NULL |
| subject_template | VARCHAR(256) |  |
| content_template | TEXT | NOT NULL |
| variables_schema | JSONB |  |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `sys_user_notification_preference`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| user_id | UUID | NOT NULL |
| notification_type | VARCHAR(64) | NOT NULL |
| channel | VARCHAR(32) | NOT NULL |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| quiet_hours_start | TIME |  |
| quiet_hours_end | TIME |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## db_product (5 tables)

### `prod_category`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| category_code | VARCHAR(64) | NOT NULL, UNIQUE |
| category_name | VARCHAR(128) | NOT NULL |
| parent_id | UUID |  |
| level | SMALLINT | NOT NULL, DEFAULT 1 |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| icon_url | VARCHAR(512) |  |
| image_url | VARCHAR(512) |  |
| description | TEXT |  |
| is_leaf | BOOLEAN | NOT NULL, DEFAULT FALSE |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| seo_title | VARCHAR(256) |  |
| seo_keywords | VARCHAR(512) |  |
| seo_description | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `prod_brand`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| brand_code | VARCHAR(64) | NOT NULL, UNIQUE |
| brand_name | VARCHAR(128) | NOT NULL |
| brand_name_en | VARCHAR(128) |  |
| logo_url | VARCHAR(512) |  |
| description | TEXT |  |
| website | VARCHAR(256) |  |
| country | VARCHAR(64) |  |
| established_year | SMALLINT |  |
| featured | BOOLEAN | NOT NULL, DEFAULT FALSE |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `prod_spu`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| spu_code | VARCHAR(128) | NOT NULL, UNIQUE |
| spu_name | VARCHAR(256) | NOT NULL |
| category_id | UUID | NOT NULL |
| brand_id | UUID |  |
| description | TEXT |  |
| detail_html | TEXT |  |
| images | JSONB | DEFAULT '[]' |
| main_image | VARCHAR(512) |  |
| video_url | VARCHAR(512) |  |
| min_price | DECIMAL(12, 2) |  |
| max_price | DECIMAL(12, 2) |  |
| total_stock | INT | DEFAULT 0 |
| total_sales | INT | DEFAULT 0 |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| seo_title | VARCHAR(256) |  |
| seo_keywords | VARCHAR(512) |  |
| seo_description | TEXT |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| published_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `prod_sku`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| spu_id | UUID | NOT NULL |
| sku_code | VARCHAR(128) | NOT NULL, UNIQUE |
| sku_name | VARCHAR(256) | NOT NULL |
| attributes | JSONB | NOT NULL, DEFAULT '{}' |
| original_price | DECIMAL(12, 2) | NOT NULL |
| selling_price | DECIMAL(12, 2) | NOT NULL |
| cost_price | DECIMAL(12, 2) |  |
| stock | INT | DEFAULT 0 |
| available_stock | INT | DEFAULT 0 |
| locked_stock | INT | DEFAULT 0 |
| sales_count | INT | DEFAULT 0 |
| weight | DECIMAL(10, 2) |  |
| volume | DECIMAL(10, 2) |  |
| barcode | VARCHAR(64) |  |
| image_url | VARCHAR(512) |  |
| images | JSONB | DEFAULT '[]' |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `prod_attribute_template`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| template_name | VARCHAR(128) | NOT NULL |
| category_id | UUID |  |
| attributes | JSONB | NOT NULL, DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

## db_inventory (5 tables)

### `inv_inventory`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| total_stock | INT | NOT NULL, DEFAULT 0 |
| available_stock | INT | NOT NULL, DEFAULT 0 |
| locked_stock | INT | NOT NULL, DEFAULT 0 |
| damaged_stock | INT | NOT NULL, DEFAULT 0 |
| safety_stock | INT | DEFAULT 0 |
| max_stock | INT |  |
| location_code | VARCHAR(64) |  |
| average_cost | DECIMAL(18, 6) | DEFAULT 0 |
| version | INT | NOT NULL, DEFAULT 0 |
| last_inbound_at | TIMESTAMP |  |
| last_outbound_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |
| legacy_sku_id | BIGINT | via migration |

### `inv_reservation`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| reservation_no | VARCHAR(128) | NOT NULL |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| user_id | UUID |  |
| quantity | INT | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| expire_at | TIMESTAMP | NOT NULL |
| reserved_at | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| confirmed_at | TIMESTAMP |  |
| released_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `inv_log`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| operation_type | SMALLINT | NOT NULL |
| quantity | INT | NOT NULL |
| before_stock | INT | NOT NULL |
| after_stock | INT | NOT NULL |
| reference_type | VARCHAR(64) |  |
| reference_id | UUID |  |
| reference_no | VARCHAR(128) |  |
| operator_id | UUID |  |
| operator_name | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| extra_data | JSONB | DEFAULT '{}' |
| tenant_id | UUID | via migration, NOT NULL |
| business_type | VARCHAR(32) | via migration |
| reason | VARCHAR(512) | via migration |
| business_key | VARCHAR(128) | via migration |
| request_id | VARCHAR(128) | via migration |
| before_total | INT | via migration |
| before_available | INT | via migration |
| before_locked | INT | via migration |
| before_damaged | INT | via migration |
| after_total | INT | via migration |
| after_available | INT | via migration |
| after_locked | INT | via migration |
| after_damaged | INT | via migration |
| ledger_source | VARCHAR(16) | via migration, NOT NULL |
| legacy_sku_id | BIGINT | via migration |
| warehouse_code | VARCHAR(64) | via migration |
| batch_no | VARCHAR(128) | via migration |
| expiry_date | DATE | via migration |

### `inv_snapshot`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| snapshot_date | DATE | NOT NULL |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| total_stock | INT | NOT NULL |
| available_stock | INT | NOT NULL |
| locked_stock | INT | NOT NULL |
| damaged_stock | INT | NOT NULL |
| average_cost | DECIMAL(12, 2) |  |
| total_value | DECIMAL(15, 2) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| tenant_id | UUID | via migration, NOT NULL |

### `inv_alert`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| sku_id | UUID | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| alert_type | SMALLINT | NOT NULL |
| current_stock | INT |  |
| safety_stock | INT |  |
| threshold_value | INT |  |
| is_resolved | BOOLEAN | NOT NULL, DEFAULT FALSE |
| resolved_at | TIMESTAMP |  |
| resolved_by | UUID |  |
| notified | BOOLEAN | NOT NULL, DEFAULT FALSE |
| notified_at | TIMESTAMP |  |
| notify_to_user_ids | UUID[] |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

## db_order (5 tables)

### `ord_order`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| order_no | VARCHAR(128) | NOT NULL |
| user_id | UUID | NOT NULL |
| username | VARCHAR(128) |  |
| order_type | SMALLINT | NOT NULL, DEFAULT 1 |
| order_source | VARCHAR(32) | DEFAULT 'WEB' |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| total_amount | DECIMAL(12, 2) | NOT NULL |
| discount_amount | DECIMAL(12, 2) | DEFAULT 0 |
| freight_amount | DECIMAL(12, 2) | DEFAULT 0 |
| payable_amount | DECIMAL(12, 2) | NOT NULL |
| payment_method | SMALLINT |  |
| payment_no | VARCHAR(128) |  |
| paid_amount | DECIMAL(12, 2) | DEFAULT 0 |
| paid_at | TIMESTAMP |  |
| shipping_address | JSONB | NOT NULL |
| invoice_required | BOOLEAN | DEFAULT FALSE |
| invoice_info | JSONB |  |
| warehouse_id | UUID |  |
| waybill_no | VARCHAR(128) |  |
| carrier | VARCHAR(128) |  |
| shipped_at | TIMESTAMP |  |
| estimated_arrival | TIMESTAMP |  |
| payment_deadline | TIMESTAMP |  |
| auto_cancel_at | TIMESTAMP |  |
| auto_complete_at | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| cancelled_at | TIMESTAMP |  |
| cancel_reason | TEXT |  |
| reservation_id | UUID |  |
| buyer_message | TEXT |  |
| seller_message | TEXT |  |
| tags | VARCHAR(64)[] |  |
| extra_data | JSONB | DEFAULT '{}' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |
| version | INTEGER | via migration, NOT NULL |

### `ord_order_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| sku_id | UUID | NOT NULL |
| spu_id | UUID | NOT NULL |
| sku_code | VARCHAR(128) |  |
| sku_name | VARCHAR(256) | NOT NULL |
| spu_name | VARCHAR(256) |  |
| attributes | JSONB | DEFAULT '{}' |
| image_url | VARCHAR(512) |  |
| original_price | DECIMAL(12, 2) | NOT NULL |
| selling_price | DECIMAL(12, 2) | NOT NULL |
| quantity | INT | NOT NULL |
| subtotal | DECIMAL(12, 2) | NOT NULL |
| discount_amount | DECIMAL(12, 2) | DEFAULT 0 |
| final_amount | DECIMAL(12, 2) | NOT NULL |
| warehouse_id | UUID |  |
| refund_quantity | INT | DEFAULT 0 |
| refund_amount | DECIMAL(12, 2) | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `ord_status_history`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| from_status | SMALLINT |  |
| to_status | SMALLINT | NOT NULL |
| event | VARCHAR(64) |  |
| operator_id | UUID |  |
| operator_name | VARCHAR(128) |  |
| operator_type | VARCHAR(32) |  |
| remark | TEXT |  |
| extra_data | JSONB | DEFAULT '{}' |
| transitioned_at | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| tenant_id | UUID | via migration, NOT NULL |

### `ord_payment`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| payment_no | VARCHAR(128) | NOT NULL, UNIQUE |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| user_id | UUID | NOT NULL |
| payment_method | SMALLINT | NOT NULL |
| payment_channel | VARCHAR(64) |  |
| payment_amount | DECIMAL(12, 2) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| third_party_no | VARCHAR(256) |  |
| third_party_response | JSONB |  |
| initiated_at | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| paid_at | TIMESTAMP |  |
| failed_at | TIMESTAMP |  |
| refunded_at | TIMESTAMP |  |
| refund_amount | DECIMAL(12, 2) | DEFAULT 0 |
| refund_reason | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `ord_refund`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| refund_no | VARCHAR(128) | NOT NULL, UNIQUE |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| user_id | UUID | NOT NULL |
| refund_type | SMALLINT | NOT NULL |
| reason | VARCHAR(256) | NOT NULL |
| description | TEXT |  |
| evidence_images | JSONB | DEFAULT '[]' |
| refund_items | JSONB | NOT NULL |
| refund_amount | DECIMAL(12, 2) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| approved_at | TIMESTAMP |  |
| rejected_at | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| handler_id | UUID |  |
| handler_name | VARCHAR(128) |  |
| handler_remark | TEXT |  |
| return_waybill_no | VARCHAR(128) |  |
| return_carrier | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

## db_warehouse (7 tables)

### `wms_warehouse`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| warehouse_code | VARCHAR(64) | NOT NULL, UNIQUE |
| warehouse_name | VARCHAR(128) | NOT NULL |
| warehouse_type | SMALLINT | NOT NULL, DEFAULT 1 |
| province | VARCHAR(64) |  |
| city | VARCHAR(64) |  |
| district | VARCHAR(64) |  |
| address | TEXT |  |
| longitude | DECIMAL(11, 8) |  |
| latitude | DECIMAL(10, 8) |  |
| manager_id | UUID |  |
| manager_name | VARCHAR(128) |  |
| phone | VARCHAR(32) |  |
| email | VARCHAR(128) |  |
| total_capacity | INT |  |
| used_capacity | INT | DEFAULT 0 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `wms_location`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| warehouse_id | UUID | NOT NULL |
| location_code | VARCHAR(64) | NOT NULL |
| zone | VARCHAR(32) |  |
| shelf | VARCHAR(32) |  |
| layer | VARCHAR(32) |  |
| position | VARCHAR(32) |  |
| location_type | SMALLINT | NOT NULL, DEFAULT 1 |
| max_capacity | INT |  |
| current_capacity | INT | DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `wms_inbound`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| inbound_no | VARCHAR(128) | NOT NULL, UNIQUE |
| warehouse_id | UUID | NOT NULL |
| inbound_type | SMALLINT | NOT NULL |
| source_type | VARCHAR(32) |  |
| source_id | UUID |  |
| source_no | VARCHAR(128) |  |
| supplier_id | UUID |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| total_quantity | INT | DEFAULT 0 |
| received_quantity | INT | DEFAULT 0 |
| expected_at | TIMESTAMP |  |
| started_at | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| operator_id | UUID |  |
| operator_name | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |
| version | INTEGER | via migration, NOT NULL |

### `wms_inbound_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| inbound_id | UUID | NOT NULL |
| inbound_no | VARCHAR(128) | NOT NULL |
| sku_id | UUID | NOT NULL |
| sku_code | VARCHAR(128) |  |
| sku_name | VARCHAR(256) |  |
| location_id | UUID |  |
| location_code | VARCHAR(64) |  |
| plan_quantity | INT | NOT NULL |
| actual_quantity | INT | DEFAULT 0 |
| quality_status | SMALLINT | DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | VARCHAR(64) |  |
| update_time | TIMESTAMP |  |
| update_by | VARCHAR(64) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `wms_outbound`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| outbound_no | VARCHAR(128) | NOT NULL, UNIQUE |
| warehouse_id | UUID | NOT NULL |
| outbound_type | SMALLINT | NOT NULL |
| source_type | VARCHAR(32) |  |
| source_id | UUID |  |
| source_no | VARCHAR(128) |  |
| priority | SMALLINT | DEFAULT 1 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| total_quantity | INT | DEFAULT 0 |
| picked_quantity | INT | DEFAULT 0 |
| picking_path | JSONB |  |
| total_distance | INT |  |
| expected_at | TIMESTAMP |  |
| started_at | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| picker_id | UUID |  |
| picker_name | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |
| version | INTEGER | via migration, NOT NULL |

### `wms_outbound_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| outbound_id | UUID | NOT NULL |
| outbound_no | VARCHAR(128) | NOT NULL |
| sku_id | UUID | NOT NULL |
| sku_code | VARCHAR(128) |  |
| sku_name | VARCHAR(256) |  |
| location_id | UUID |  |
| location_code | VARCHAR(64) |  |
| plan_quantity | INT | NOT NULL |
| actual_quantity | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | VARCHAR(64) |  |
| update_time | TIMESTAMP |  |
| update_by | VARCHAR(64) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `wms_wave_picking`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| wave_no | VARCHAR(128) | NOT NULL, UNIQUE |
| warehouse_id | UUID | NOT NULL |
| outbound_ids | UUID[] |  |
| order_count | INT | DEFAULT 0 |
| total_items | INT | DEFAULT 0 |
| picking_path | JSONB |  |
| total_distance | INT |  |
| optimization_rate | DECIMAL(5, 2) |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| picker_id | UUID |  |
| picker_name | VARCHAR(128) |  |
| started_at | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

## db_logistics (5 tables)

### `tms_carrier`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| carrier_code | VARCHAR(64) | NOT NULL, UNIQUE |
| carrier_name | VARCHAR(128) | NOT NULL |
| carrier_type | SMALLINT | NOT NULL, DEFAULT 1 |
| contact_name | VARCHAR(128) |  |
| contact_phone | VARCHAR(32) |  |
| contact_email | VARCHAR(128) |  |
| website | VARCHAR(256) |  |
| api_url | VARCHAR(512) |  |
| api_key | VARCHAR(256) |  |
| api_secret | VARCHAR(256) |  |
| service_area | TEXT[] |  |
| service_types | VARCHAR(64)[] |  |
| base_rate | DECIMAL(10, 2) |  |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `tms_waybill`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| waybill_no | VARCHAR(128) | NOT NULL, UNIQUE |
| carrier_id | UUID | NOT NULL |
| carrier_name | VARCHAR(128) |  |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| sender_name | VARCHAR(128) |  |
| sender_phone | VARCHAR(32) |  |
| sender_address | JSONB |  |
| receiver_name | VARCHAR(128) | NOT NULL |
| receiver_phone | VARCHAR(32) | NOT NULL |
| receiver_address | JSONB | NOT NULL |
| goods_name | VARCHAR(256) |  |
| goods_weight | DECIMAL(10, 2) |  |
| goods_volume | DECIMAL(10, 2) |  |
| goods_value | DECIMAL(12, 2) |  |
| freight_amount | DECIMAL(10, 2) | DEFAULT 0 |
| insurance_amount | DECIMAL(10, 2) | DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| estimated_delivery | TIMESTAMP |  |
| actual_delivery | TIMESTAMP |  |
| courier_id | UUID |  |
| courier_name | VARCHAR(128) |  |
| courier_phone | VARCHAR(32) |  |
| sign_type | SMALLINT |  |
| sign_person | VARCHAR(128) |  |
| sign_time | TIMESTAMP |  |
| sign_image | VARCHAR(512) |  |
| exception_type | VARCHAR(64) |  |
| exception_reason | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |
| version | INTEGER | via migration, NOT NULL |
| tracking_no | VARCHAR(128) | via migration |

### `tms_tracking`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| waybill_id | UUID | NOT NULL |
| waybill_no | VARCHAR(128) | NOT NULL |
| track_time | TIMESTAMP | NOT NULL |
| location | VARCHAR(256) |  |
| description | TEXT | NOT NULL |
| longitude | DECIMAL(11, 8) |  |
| latitude | DECIMAL(10, 8) |  |
| track_status | VARCHAR(64) |  |
| operator | VARCHAR(128) |  |
| source | VARCHAR(32) | DEFAULT 'API' |
| event_id | VARCHAR(128) |  |
| payload_hash | VARCHAR(64) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| extra_data | JSONB | DEFAULT '{}' |
| tenant_id | UUID | via migration, NOT NULL |
| tracking_no | VARCHAR(128) | via migration |

### `tms_route`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| route_no | VARCHAR(128) | NOT NULL, UNIQUE |
| delivery_date | DATE | NOT NULL |
| courier_id | UUID |  |
| courier_name | VARCHAR(128) |  |
| vehicle_no | VARCHAR(64) |  |
| vehicle_type | VARCHAR(32) |  |
| start_location | VARCHAR(256) |  |
| end_location | VARCHAR(256) |  |
| waypoints | JSONB |  |
| waybill_ids | UUID[] |  |
| waybill_count | INT | DEFAULT 0 |
| total_distance | DECIMAL(10, 2) |  |
| estimated_duration | INT |  |
| actual_duration | INT |  |
| optimization_algorithm | VARCHAR(32) |  |
| optimization_score | DECIMAL(5, 2) |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| started_at | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `tms_delivery_area`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| area_code | VARCHAR(64) | NOT NULL, UNIQUE |
| area_name | VARCHAR(128) | NOT NULL |
| province | VARCHAR(64) |  |
| city | VARCHAR(64) |  |
| districts | VARCHAR(64)[] |  |
| carrier_id | UUID |  |
| standard_duration | INT |  |
| delivery_type | VARCHAR(32) |  |
| base_freight | DECIMAL(10, 2) | DEFAULT 0 |
| additional_freight | DECIMAL(10, 2) | DEFAULT 0 |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

## db_supplier (5 tables)

### `sup_supplier`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| supplier_code | VARCHAR(64) | NOT NULL, UNIQUE |
| supplier_name | VARCHAR(256) | NOT NULL |
| supplier_name_en | VARCHAR(256) |  |
| supplier_type | SMALLINT | NOT NULL, DEFAULT 1 |
| business_type | VARCHAR(64)[] |  |
| legal_person | VARCHAR(128) |  |
| registered_capital | DECIMAL(15, 2) |  |
| registration_no | VARCHAR(64) |  |
| tax_no | VARCHAR(64) |  |
| establishment_date | DATE |  |
| contact_name | VARCHAR(128) |  |
| contact_phone | VARCHAR(32) |  |
| contact_email | VARCHAR(128) |  |
| contact_address | TEXT |  |
| bank_name | VARCHAR(128) |  |
| bank_account | VARCHAR(64) |  |
| bank_account_name | VARCHAR(128) |  |
| credit_rating | VARCHAR(2) |  |
| quality_score | DECIMAL(3, 1) |  |
| delivery_score | DECIMAL(3, 1) |  |
| service_score | DECIMAL(3, 1) |  |
| cooperation_start_date | DATE |  |
| cooperation_status | SMALLINT | DEFAULT 1 |
| payment_terms | VARCHAR(64) |  |
| payment_method | VARCHAR(32) |  |
| business_license | VARCHAR(512) |  |
| certificates | JSONB | DEFAULT '[]' |
| website | VARCHAR(256) |  |
| supplier_level | INT |  |
| audit_status | INT |  |
| audit_remark | TEXT |  |
| audited_by | UUID |  |
| audited_at | TIMESTAMP |  |
| risk_level | INT |  |
| blacklisted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| blacklist_reason | TEXT |  |
| blacklisted_at | TIMESTAMP |  |
| overall_score | DECIMAL(5, 2) |  |
| last_evaluation_at | TIMESTAMP |  |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `sup_purchase_order`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| purchase_no | VARCHAR(128) | NOT NULL |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) |  |
| purchase_type | SMALLINT | NOT NULL, DEFAULT 1 |
| total_amount | DECIMAL(15, 2) | NOT NULL |
| tax_amount | DECIMAL(15, 2) | DEFAULT 0 |
| freight_amount | DECIMAL(12, 2) | DEFAULT 0 |
| payable_amount | DECIMAL(15, 2) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| warehouse_id | UUID |  |
| expected_delivery | TIMESTAMP |  |
| actual_delivery | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| cancelled_at | TIMESTAMP |  |
| buyer_id | UUID |  |
| buyer_name | VARCHAR(128) |  |
| approver_id | UUID |  |
| approver_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| payment_status | SMALLINT | DEFAULT 0 |
| paid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |
| version | INTEGER | via migration, NOT NULL |

### `sup_purchase_order_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| purchase_id | UUID | NOT NULL |
| purchase_no | VARCHAR(128) | NOT NULL |
| sku_id | UUID | NOT NULL |
| sku_code | VARCHAR(128) |  |
| sku_name | VARCHAR(256) | NOT NULL |
| quantity | INT | NOT NULL |
| received_quantity | INT | DEFAULT 0 |
| unit_price | DECIMAL(12, 2) | NOT NULL |
| tax_rate | DECIMAL(5, 4) | DEFAULT 0 |
| subtotal | DECIMAL(15, 2) | NOT NULL |
| quality_requirement | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `sup_supplier_evaluation`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| supplier_id | UUID | NOT NULL |
| evaluation_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| quality_score | DECIMAL(3, 1) |  |
| delivery_score | DECIMAL(3, 1) |  |
| service_score | DECIMAL(3, 1) |  |
| price_score | DECIMAL(3, 1) |  |
| total_score | DECIMAL(3, 1) |  |
| purchase_count | INT | DEFAULT 0 |
| total_amount | DECIMAL(15, 2) | DEFAULT 0 |
| on_time_delivery_rate | DECIMAL(5, 2) |  |
| quality_pass_rate | DECIMAL(5, 2) |  |
| evaluator_id | UUID |  |
| evaluator_name | VARCHAR(128) |  |
| evaluated_at | TIMESTAMP |  |
| improvement_suggestions | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

### `sup_settlement`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| settlement_no | VARCHAR(128) | NOT NULL, UNIQUE |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) |  |
| settlement_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| purchase_order_ids | UUID[] |  |
| purchase_count | INT | DEFAULT 0 |
| total_amount | DECIMAL(15, 2) | NOT NULL |
| discount_amount | DECIMAL(15, 2) | DEFAULT 0 |
| actual_amount | DECIMAL(15, 2) | NOT NULL |
| payment_amount | DECIMAL(15, 2) | DEFAULT 0 |
| payment_date | DATE |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| approver_id | UUID |  |
| approver_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| tenant_id | UUID | via migration, NOT NULL |

## db_tenant (7 tables)

### `tenant`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_code | VARCHAR(64) | NOT NULL, UNIQUE |
| tenant_name | VARCHAR(256) | NOT NULL |
| tenant_name_en | VARCHAR(256) |  |
| tenant_type | SMALLINT | NOT NULL, DEFAULT 1 |
| company_name | VARCHAR(256) |  |
| legal_person | VARCHAR(128) |  |
| registration_no | VARCHAR(64) |  |
| tax_no | VARCHAR(64) |  |
| industry | VARCHAR(64) |  |
| company_size | SMALLINT |  |
| contact_name | VARCHAR(128) |  |
| contact_phone | VARCHAR(32) |  |
| contact_email | VARCHAR(128) |  |
| address | JSONB |  |
| admin_user_id | UUID |  |
| admin_username | VARCHAR(128) |  |
| admin_email | VARCHAR(128) |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| trial_start_date | DATE |  |
| trial_end_date | DATE |  |
| contract_start_date | DATE |  |
| contract_end_date | DATE |  |
| activated_at | TIMESTAMP |  |
| suspended_at | TIMESTAMP |  |
| logo_url | VARCHAR(512) |  |
| domain | VARCHAR(256) |  |
| theme_config | JSONB | DEFAULT '{}' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `tenant_package`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| package_code | VARCHAR(64) | NOT NULL, UNIQUE |
| package_name | VARCHAR(128) | NOT NULL |
| package_level | SMALLINT | NOT NULL |
| price_monthly | DECIMAL(12, 2) | DEFAULT 0 |
| price_yearly | DECIMAL(12, 2) | DEFAULT 0 |
| discount_rate | DECIMAL(5, 4) | DEFAULT 0 |
| max_users | INT | DEFAULT 10 |
| max_warehouses | INT | DEFAULT 5 |
| max_skus | INT | DEFAULT 10000 |
| max_orders_per_day | INT | DEFAULT 1000 |
| max_storage_gb | INT | DEFAULT 10 |
| max_api_calls_per_day | INT | DEFAULT 10000 |
| features | JSONB | DEFAULT '{}' |
| description | TEXT |  |
| highlights | JSONB | DEFAULT '[]' |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| is_trial | BOOLEAN | DEFAULT FALSE |
| trial_days | INT | DEFAULT 15 |
| sort_order | INT | DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `tenant_subscription`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| package_id | UUID | NOT NULL |
| subscription_type | SMALLINT | NOT NULL, DEFAULT 1 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| auto_renew | BOOLEAN | DEFAULT TRUE |
| original_price | DECIMAL(12, 2) | NOT NULL |
| actual_price | DECIMAL(12, 2) | NOT NULL |
| discount_amount | DECIMAL(12, 2) | DEFAULT 0 |
| payment_status | SMALLINT | DEFAULT 0 |
| paid_at | TIMESTAMP |  |
| payment_no | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| remark | TEXT |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |

### `tenant_resource_quota`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| max_users | INT | DEFAULT 10 |
| current_users | INT | DEFAULT 0 |
| max_warehouses | INT | DEFAULT 5 |
| current_warehouses | INT | DEFAULT 0 |
| max_skus | INT | DEFAULT 10000 |
| current_skus | INT | DEFAULT 0 |
| max_orders_per_day | INT | DEFAULT 1000 |
| current_orders_today | INT | DEFAULT 0 |
| last_order_reset_date | DATE | DEFAULT CURRENT_DATE |
| max_storage_gb | INT | DEFAULT 10 |
| current_storage_gb | DECIMAL(10, 2) | DEFAULT 0 |
| max_api_calls_per_day | INT | DEFAULT 10000 |
| current_api_calls_today | INT | DEFAULT 0 |
| last_api_reset_date | DATE | DEFAULT CURRENT_DATE |
| custom_quotas | JSONB | DEFAULT '{}' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

### `tenant_config`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| config_category | VARCHAR(64) | NOT NULL |
| config_key | VARCHAR(128) | NOT NULL |
| config_value | TEXT |  |
| value_type | VARCHAR(32) | DEFAULT 'STRING' |
| description | TEXT |  |
| default_value | TEXT |  |
| is_encrypted | BOOLEAN | DEFAULT FALSE |
| is_public | BOOLEAN | DEFAULT FALSE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |

### `tenant_feature`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| feature_code | VARCHAR(64) | NOT NULL |
| feature_name | VARCHAR(128) | NOT NULL |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| is_beta | BOOLEAN | DEFAULT FALSE |
| usage_limit | INT |  |
| current_usage | INT | DEFAULT 0 |
| expire_at | TIMESTAMP |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |

### `tenant_operation_log`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| operation_type | VARCHAR(64) | NOT NULL |
| operation_module | VARCHAR(64) |  |
| operation_desc | TEXT |  |
| operator_id | UUID |  |
| operator_name | VARCHAR(128) |  |
| operator_ip | VARCHAR(64) |  |
| user_agent | TEXT |  |
| request_url | VARCHAR(512) |  |
| request_method | VARCHAR(16) |  |
| request_params | JSONB |  |
| response_status | INT |  |
| execution_time | INT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## db_finance (8 tables)

### `freight_rule`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| rule_code | VARCHAR(64) | NOT NULL |
| rule_name | VARCHAR(128) | NOT NULL |
| carrier_id | UUID |  |
| carrier_name | VARCHAR(128) |  |
| region_type | VARCHAR(32) |  |
| regions | TEXT[] |  |
| billing_type | SMALLINT | NOT NULL, DEFAULT 1 |
| first_weight | DECIMAL(10, 2) | DEFAULT 1 |
| first_price | DECIMAL(10, 2) | DEFAULT 0 |
| additional_weight | DECIMAL(10, 2) | DEFAULT 1 |
| additional_price | DECIMAL(10, 2) | DEFAULT 0 |
| free_threshold | DECIMAL(12, 2) |  |
| fixed_freight | DECIMAL(10, 2) |  |
| remote_area_fee | DECIMAL(10, 2) | DEFAULT 0 |
| handling_fee | DECIMAL(10, 2) | DEFAULT 0 |
| priority | INT | DEFAULT 0 |
| effective_date | DATE | NOT NULL |
| expiry_date | DATE |  |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `freight_calc_record`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| rule_id | UUID |  |
| rule_code | VARCHAR(64) |  |
| total_weight | DECIMAL(10, 2) |  |
| total_volume | DECIMAL(10, 2) |  |
| total_quantity | INT |  |
| order_amount | DECIMAL(12, 2) |  |
| receiver_province | VARCHAR(64) |  |
| receiver_city | VARCHAR(64) |  |
| receiver_district | VARCHAR(64) |  |
| base_freight | DECIMAL(10, 2) | DEFAULT 0 |
| remote_area_fee | DECIMAL(10, 2) | DEFAULT 0 |
| handling_fee | DECIMAL(10, 2) | DEFAULT 0 |
| discount_amount | DECIMAL(10, 2) | DEFAULT 0 |
| final_freight | DECIMAL(10, 2) | NOT NULL |
| is_free | BOOLEAN | DEFAULT FALSE |
| free_reason | VARCHAR(256) |  |
| calc_detail | JSONB |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

### `settlement_order`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| settlement_no | VARCHAR(128) | NOT NULL |
| settlement_type | SMALLINT | NOT NULL |
| partner_type | VARCHAR(32) | NOT NULL |
| partner_id | UUID | NOT NULL |
| partner_name | VARCHAR(256) |  |
| settlement_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| total_amount | DECIMAL(15, 2) | NOT NULL |
| discount_amount | DECIMAL(15, 2) | DEFAULT 0 |
| adjustment_amount | DECIMAL(15, 2) | DEFAULT 0 |
| actual_amount | DECIMAL(15, 2) | NOT NULL |
| paid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| unpaid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| approver_id | UUID |  |
| approver_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| attachments | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| currency | CHAR(3) | via migration, NOT NULL |
| tax_rate | DECIMAL(6,4) | via migration |

### `settlement_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| settlement_id | UUID | NOT NULL |
| settlement_no | VARCHAR(128) | NOT NULL |
| document_type | VARCHAR(32) | NOT NULL |
| document_id | UUID | NOT NULL |
| document_no | VARCHAR(128) | NOT NULL |
| document_date | DATE |  |
| amount | DECIMAL(15, 2) | NOT NULL |
| discount | DECIMAL(15, 2) | DEFAULT 0 |
| actual_amount | DECIMAL(15, 2) | NOT NULL |
| is_settled | BOOLEAN | DEFAULT FALSE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

### `invoice`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| invoice_no | VARCHAR(128) | NOT NULL |
| invoice_type | SMALLINT | NOT NULL |
| invoice_kind | SMALLINT | NOT NULL |
| party_type | VARCHAR(32) | NOT NULL |
| party_id | UUID | NOT NULL |
| party_name | VARCHAR(256) | NOT NULL |
| party_tax_no | VARCHAR(64) | NOT NULL |
| invoice_code | VARCHAR(64) |  |
| invoice_number | VARCHAR(64) |  |
| invoice_date | DATE |  |
| amount | DECIMAL(15, 2) | NOT NULL |
| tax_amount | DECIMAL(15, 2) | DEFAULT 0 |
| total_amount | DECIMAL(15, 2) | NOT NULL |
| tax_rate | DECIMAL(5, 4) | DEFAULT 0 |
| related_orders | UUID[] |  |
| settlement_id | UUID |  |
| issuer_name | VARCHAR(128) |  |
| issue_date | DATE |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| invoice_file_url | VARCHAR(512) |  |
| invoice_pdf_url | VARCHAR(512) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| currency | CHAR(3) | via migration, NOT NULL |

### `payment_record`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| payment_no | VARCHAR(128) | NOT NULL |
| payment_type | SMALLINT | NOT NULL |
| payment_direction | SMALLINT | NOT NULL |
| party_type | VARCHAR(32) | NOT NULL |
| party_id | UUID | NOT NULL |
| party_name | VARCHAR(256) |  |
| settlement_id | UUID |  |
| settlement_no | VARCHAR(128) |  |
| invoice_id | UUID |  |
| payment_amount | DECIMAL(15, 2) | NOT NULL |
| payment_method | SMALLINT | NOT NULL |
| payment_channel | VARCHAR(64) |  |
| payer_bank | VARCHAR(128) |  |
| payer_account | VARCHAR(64) |  |
| payee_bank | VARCHAR(128) |  |
| payee_account | VARCHAR(64) |  |
| third_party_no | VARCHAR(256) |  |
| third_party_response | JSONB |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| payment_date | DATE | NOT NULL |
| completed_at | TIMESTAMP |  |
| approver_id | UUID |  |
| approver_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| voucher_url | VARCHAR(512) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| remark | TEXT |  |

### `reconciliation_record`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| reconciliation_no | VARCHAR(128) | NOT NULL |
| party_type | VARCHAR(32) | NOT NULL |
| party_id | UUID | NOT NULL |
| party_name | VARCHAR(256) |  |
| reconciliation_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| our_total_amount | DECIMAL(15, 2) | DEFAULT 0 |
| our_paid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| our_unpaid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| their_total_amount | DECIMAL(15, 2) | DEFAULT 0 |
| their_paid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| their_unpaid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| diff_amount | DECIMAL(15, 2) | DEFAULT 0 |
| has_diff | BOOLEAN | DEFAULT FALSE |
| diff_reason | TEXT |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| reconciler_id | UUID |  |
| reconciler_name | VARCHAR(128) |  |
| reconciled_at | TIMESTAMP |  |
| confirmer_id | UUID |  |
| confirmer_name | VARCHAR(128) |  |
| confirmed_at | TIMESTAMP |  |
| attachments | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |
| diff_type | VARCHAR(32) | via migration |
| rejected_by | UUID | via migration |
| rejected_at | TIMESTAMP | via migration |
| reject_reason | TEXT | via migration |

### `platform_service_fee`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| fee_type | SMALLINT | NOT NULL |
| billing_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| order_count | INT | DEFAULT 0 |
| transaction_amount | DECIMAL(15, 2) | DEFAULT 0 |
| storage_used_gb | DECIMAL(10, 2) | DEFAULT 0 |
| api_calls | INT | DEFAULT 0 |
| fee_rate | DECIMAL(5, 4) |  |
| unit_price | DECIMAL(10, 2) |  |
| base_fee | DECIMAL(12, 2) | DEFAULT 0 |
| transaction_fee | DECIMAL(12, 2) | DEFAULT 0 |
| storage_fee | DECIMAL(12, 2) | DEFAULT 0 |
| api_fee | DECIMAL(12, 2) | DEFAULT 0 |
| total_fee | DECIMAL(12, 2) | NOT NULL |
| discount_amount | DECIMAL(12, 2) | DEFAULT 0 |
| final_fee | DECIMAL(12, 2) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| paid_amount | DECIMAL(12, 2) | DEFAULT 0 |
| paid_at | TIMESTAMP |  |
| invoice_id | UUID |  |
| invoice_no | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

## db_purchase (15 tables)

### `pur_request`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| request_no | VARCHAR(128) | NOT NULL, UNIQUE |
| request_type | SMALLINT | NOT NULL, DEFAULT 1 |
| priority | SMALLINT | NOT NULL, DEFAULT 2 |
| dept_id | UUID | NOT NULL |
| dept_name | VARCHAR(256) |  |
| requester_id | UUID | NOT NULL |
| requester_name | VARCHAR(128) |  |
| requester_phone | VARCHAR(32) |  |
| expected_delivery | TIMESTAMP | NOT NULL |
| purpose | TEXT | NOT NULL |
| budget_amount | DECIMAL(15, 2) |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| approval_flow_id | UUID |  |
| current_approver_id | UUID |  |
| current_approver_name | VARCHAR(128) |  |
| submitted_at | TIMESTAMP |  |
| approved_at | TIMESTAMP |  |
| rejected_at | TIMESTAMP |  |
| reject_reason | TEXT |  |
| converted | BOOLEAN | DEFAULT FALSE |
| purchase_order_id | UUID |  |
| purchase_order_no | VARCHAR(128) |  |
| attachments | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_request_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| request_id | UUID | NOT NULL |
| request_no | VARCHAR(128) | NOT NULL |
| material_code | VARCHAR(128) |  |
| material_name | VARCHAR(256) | NOT NULL |
| material_spec | VARCHAR(512) |  |
| material_category | VARCHAR(128) |  |
| quantity | DECIMAL(12, 3) | NOT NULL |
| unit | VARCHAR(32) | NOT NULL |
| budget_price | DECIMAL(12, 2) |  |
| requirement_desc | TEXT |  |
| quality_standard | VARCHAR(256) |  |
| suggested_supplier_id | UUID |  |
| suggested_supplier_name | VARCHAR(256) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

### `pur_plan`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| plan_no | VARCHAR(128) | NOT NULL, UNIQUE |
| plan_name | VARCHAR(256) | NOT NULL |
| plan_type | SMALLINT | NOT NULL, DEFAULT 1 |
| plan_period | VARCHAR(32) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| total_budget | DECIMAL(15, 2) |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| approved_by | UUID |  |
| approved_by_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| execution_rate | DECIMAL(5, 2) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_plan_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| plan_id | UUID | NOT NULL |
| plan_no | VARCHAR(128) | NOT NULL |
| material_code | VARCHAR(128) | NOT NULL |
| material_name | VARCHAR(256) | NOT NULL |
| material_category | VARCHAR(128) |  |
| planned_quantity | DECIMAL(12, 3) | NOT NULL |
| unit | VARCHAR(32) | NOT NULL |
| purchased_quantity | DECIMAL(12, 3) | DEFAULT 0 |
| budget_price | DECIMAL(12, 2) |  |
| budget_amount | DECIMAL(15, 2) |  |
| expected_delivery | DATE |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

### `pur_rfq`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| rfq_no | VARCHAR(128) | NOT NULL, UNIQUE |
| rfq_title | VARCHAR(256) | NOT NULL |
| request_id | UUID |  |
| request_no | VARCHAR(128) |  |
| rfq_type | SMALLINT | NOT NULL, DEFAULT 1 |
| inquiry_method | SMALLINT | NOT NULL, DEFAULT 1 |
| deadline | TIMESTAMP | NOT NULL |
| quotation_requirement | TEXT |  |
| payment_terms | VARCHAR(256) |  |
| delivery_terms | VARCHAR(256) |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| initiator_id | UUID | NOT NULL |
| initiator_name | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_rfq_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| rfq_id | UUID | NOT NULL |
| rfq_no | VARCHAR(128) | NOT NULL |
| material_code | VARCHAR(128) | NOT NULL |
| material_name | VARCHAR(256) | NOT NULL |
| material_spec | VARCHAR(512) |  |
| quantity | DECIMAL(12, 3) | NOT NULL |
| unit | VARCHAR(32) | NOT NULL |
| technical_requirement | TEXT |  |
| quality_standard | VARCHAR(256) |  |
| delivery_requirement | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

### `pur_quotation`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| quotation_no | VARCHAR(128) | NOT NULL, UNIQUE |
| rfq_id | UUID | NOT NULL |
| rfq_no | VARCHAR(128) | NOT NULL |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) | NOT NULL |
| supplier_contact | VARCHAR(128) |  |
| supplier_phone | VARCHAR(32) |  |
| supplier_email | VARCHAR(128) |  |
| total_amount | DECIMAL(15, 2) | NOT NULL |
| tax_rate | DECIMAL(5, 4) | DEFAULT 0 |
| payment_terms | VARCHAR(256) |  |
| payment_method | VARCHAR(128) |  |
| delivery_terms | VARCHAR(256) |  |
| delivery_period | VARCHAR(128) |  |
| warranty_period | VARCHAR(128) |  |
| warranty_terms | TEXT |  |
| valid_from | DATE | NOT NULL |
| valid_until | DATE | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| is_selected | BOOLEAN | DEFAULT FALSE |
| selected_by | UUID |  |
| selected_by_name | VARCHAR(128) |  |
| selected_at | TIMESTAMP |  |
| attachments | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_quotation_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| quotation_id | UUID | NOT NULL |
| quotation_no | VARCHAR(128) | NOT NULL |
| rfq_item_id | UUID | NOT NULL |
| material_code | VARCHAR(128) | NOT NULL |
| material_name | VARCHAR(256) | NOT NULL |
| material_spec | VARCHAR(512) |  |
| quantity | DECIMAL(12, 3) | NOT NULL |
| unit | VARCHAR(32) | NOT NULL |
| unit_price | DECIMAL(12, 2) | NOT NULL |
| tax_rate | DECIMAL(5, 4) | DEFAULT 0 |
| subtotal | DECIMAL(15, 2) | NOT NULL |
| delivery_days | INT |  |
| brand | VARCHAR(128) |  |
| origin | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

### `pur_price_comparison`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| comparison_no | VARCHAR(128) | NOT NULL, UNIQUE |
| rfq_id | UUID | NOT NULL |
| rfq_no | VARCHAR(128) | NOT NULL |
| comparison_dimensions | JSONB | DEFAULT '[]' |
| recommended_supplier_id | UUID |  |
| recommended_supplier_name | VARCHAR(256) |  |
| recommendation_reason | TEXT |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| approved_by | UUID |  |
| approved_by_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| analyst_id | UUID |  |
| analyst_name | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_price_comparison_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| comparison_id | UUID | NOT NULL |
| quotation_id | UUID | NOT NULL |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) | NOT NULL |
| scores | JSONB | DEFAULT '{}' |
| total_score | DECIMAL(5, 2) |  |
| rank | INT |  |
| advantages | TEXT |  |
| disadvantages | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

### `pur_contract`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| contract_no | VARCHAR(128) | NOT NULL, UNIQUE |
| contract_name | VARCHAR(256) | NOT NULL |
| contract_type | SMALLINT | NOT NULL, DEFAULT 1 |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) | NOT NULL |
| contract_amount | DECIMAL(15, 2) | NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL |
| payment_terms | TEXT |  |
| delivery_terms | TEXT |  |
| quality_terms | TEXT |  |
| penalty_terms | TEXT |  |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| signed_by | UUID |  |
| signed_by_name | VARCHAR(128) |  |
| signed_at | TIMESTAMP |  |
| party_a_representative | VARCHAR(128) |  |
| party_a_contact | VARCHAR(128) |  |
| party_b_representative | VARCHAR(128) |  |
| party_b_contact | VARCHAR(128) |  |
| contract_files | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_order`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| request_id | UUID |  |
| request_no | VARCHAR(128) |  |
| rfq_id | UUID |  |
| quotation_id | UUID |  |
| contract_id | UUID |  |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) | NOT NULL |
| supplier_contact | VARCHAR(128) |  |
| order_type | SMALLINT | NOT NULL, DEFAULT 1 |
| total_amount | DECIMAL(15, 2) | NOT NULL |
| tax_amount | DECIMAL(15, 2) | DEFAULT 0 |
| freight_amount | DECIMAL(12, 2) | DEFAULT 0 |
| discount_amount | DECIMAL(15, 2) | DEFAULT 0 |
| payable_amount | DECIMAL(15, 2) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| warehouse_id | UUID | NOT NULL |
| warehouse_name | VARCHAR(256) |  |
| warehouse_address | TEXT |  |
| order_date | DATE | NOT NULL, DEFAULT CURRENT_DATE |
| expected_delivery | TIMESTAMP | NOT NULL |
| actual_delivery | TIMESTAMP |  |
| completed_at | TIMESTAMP |  |
| cancelled_at | TIMESTAMP |  |
| cancel_reason | TEXT |  |
| buyer_id | UUID | NOT NULL |
| buyer_name | VARCHAR(128) |  |
| buyer_phone | VARCHAR(32) |  |
| approval_flow_id | UUID |  |
| approved_by | UUID |  |
| approved_by_name | VARCHAR(128) |  |
| approved_at | TIMESTAMP |  |
| payment_status | SMALLINT | DEFAULT 0 |
| paid_amount | DECIMAL(15, 2) | DEFAULT 0 |
| payment_records | JSONB | DEFAULT '[]' |
| receipt_status | SMALLINT | DEFAULT 0 |
| receipt_records | JSONB | DEFAULT '[]' |
| quality_status | SMALLINT | DEFAULT 0 |
| quality_report_id | UUID |  |
| invoice_required | BOOLEAN | DEFAULT TRUE |
| invoice_status | SMALLINT | DEFAULT 0 |
| invoice_records | JSONB | DEFAULT '[]' |
| attachments | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_order_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| material_code | VARCHAR(128) | NOT NULL |
| material_name | VARCHAR(256) | NOT NULL |
| material_spec | VARCHAR(512) |  |
| material_category | VARCHAR(128) |  |
| sku_id | UUID |  |
| sku_code | VARCHAR(128) |  |
| quantity | DECIMAL(12, 3) | NOT NULL |
| unit | VARCHAR(32) | NOT NULL |
| received_quantity | DECIMAL(12, 3) | DEFAULT 0 |
| qualified_quantity | DECIMAL(12, 3) | DEFAULT 0 |
| unit_price | DECIMAL(12, 2) | NOT NULL |
| tax_rate | DECIMAL(5, 4) | DEFAULT 0 |
| discount_rate | DECIMAL(5, 4) | DEFAULT 0 |
| subtotal | DECIMAL(15, 2) | NOT NULL |
| delivery_date | DATE |  |
| quality_requirement | TEXT |  |
| item_remark | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

### `pur_receipt`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| receipt_no | VARCHAR(128) | NOT NULL, UNIQUE |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| supplier_id | UUID | NOT NULL |
| supplier_name | VARCHAR(256) | NOT NULL |
| warehouse_id | UUID | NOT NULL |
| warehouse_name | VARCHAR(256) |  |
| receipt_type | SMALLINT | NOT NULL, DEFAULT 1 |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| receiver_id | UUID | NOT NULL |
| receiver_name | VARCHAR(128) |  |
| received_at | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| quality_inspector_id | UUID |  |
| quality_inspector_name | VARCHAR(128) |  |
| quality_inspected_at | TIMESTAMP |  |
| quality_result | SMALLINT |  |
| quality_remark | TEXT |  |
| shelved | BOOLEAN | DEFAULT FALSE |
| shelved_by | UUID |  |
| shelved_by_name | VARCHAR(128) |  |
| shelved_at | TIMESTAMP |  |
| attachments | JSONB | DEFAULT '[]' |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| create_by | UUID |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| update_by | UUID |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | TEXT |  |

### `pur_receipt_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| receipt_id | UUID | NOT NULL |
| receipt_no | VARCHAR(128) | NOT NULL |
| order_item_id | UUID | NOT NULL |
| material_code | VARCHAR(128) | NOT NULL |
| material_name | VARCHAR(256) | NOT NULL |
| expected_quantity | DECIMAL(12, 3) | NOT NULL |
| actual_quantity | DECIMAL(12, 3) | NOT NULL |
| qualified_quantity | DECIMAL(12, 3) | DEFAULT 0 |
| unqualified_quantity | DECIMAL(12, 3) | DEFAULT 0 |
| unit | VARCHAR(32) | NOT NULL |
| batch_no | VARCHAR(128) |  |
| production_date | DATE |  |
| expiry_date | DATE |  |
| quality_result | SMALLINT |  |
| location_code | VARCHAR(128) |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |
| remark | TEXT |  |

## db_seata (4 tables)

### `global_table`

| Column | Type | Notes |
|--------|------|-------|
| xid | VARCHAR(128) | PK, NOT NULL |
| transaction_id | BIGINT | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| application_id | VARCHAR(128) | NOT NULL |
| transaction_service_group | VARCHAR(128) | NOT NULL |
| transaction_name | VARCHAR(128) |  |
| timeout | INT | NOT NULL |
| begin_time | BIGINT | NOT NULL |
| application_data | VARCHAR(2000) |  |
| gmt_create | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| gmt_modified | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `branch_table`

| Column | Type | Notes |
|--------|------|-------|
| branch_id | BIGINT | PK, NOT NULL |
| xid | VARCHAR(128) | NOT NULL |
| transaction_id | BIGINT | NOT NULL |
| resource_group_id | VARCHAR(32) |  |
| resource_id | VARCHAR(256) | NOT NULL |
| branch_type | VARCHAR(8) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| client_id | VARCHAR(64) |  |
| application_data | VARCHAR(2000) |  |
| gmt_create | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| gmt_modified | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `lock_table`

| Column | Type | Notes |
|--------|------|-------|
| row_key | VARCHAR(128) | PK, NOT NULL |
| xid | VARCHAR(128) | NOT NULL |
| transaction_id | BIGINT | NOT NULL |
| branch_id | BIGINT | NOT NULL |
| resource_id | VARCHAR(256) | NOT NULL |
| table_name | VARCHAR(64) | NOT NULL |
| pk | VARCHAR(36) | NOT NULL |
| status | SMALLINT | NOT NULL, DEFAULT 0 |
| gmt_create | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| gmt_modified | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

### `distributed_lock`

| Column | Type | Notes |
|--------|------|-------|
| lock_key | VARCHAR(128) | PK, NOT NULL |
| lock_value | VARCHAR(128) | NOT NULL |
| expire | BIGINT | NOT NULL |

## undo_log_tables (1 tables)

### `undo_log`

| Column | Type | Notes |
|--------|------|-------|
| branch_id | BIGINT | NOT NULL |
| xid | VARCHAR(128) | NOT NULL |
| context | VARCHAR(128) | NOT NULL |
| rollback_info | BYTEA | NOT NULL |
| log_status | INT | NOT NULL |
| log_created | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| log_modified | TIMESTAMP(0) | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

## inventory_tcc (1 tables)

### `inv_tcc_reservation`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGSERIAL | PK |
| tenant_id | UUID | NOT NULL |
| business_key | VARCHAR(128) | NOT NULL, UNIQUE |
| sku_id | BIGINT | NOT NULL |
| quantity | INTEGER | NOT NULL |
| xid | VARCHAR(128) | NOT NULL |
| branch_id | BIGINT | NOT NULL |
| status | VARCHAR(20) | NOT NULL, DEFAULT 'TRYING' |
| try_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| confirm_time | TIMESTAMP |  |
| cancel_time | TIMESTAMP |  |
| create_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| update_time | TIMESTAMP | DEFAULT CURRENT_TIMESTAMP |
| inventory_id | UUID | via migration |
| warehouse_id | UUID | via migration |
| sku_uuid | UUID | via migration |

## decision_tables (5 tables)

### `sys_decision_rule`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(64) | PK |
| tenant_id | UUID |  |
| engine_type | VARCHAR(32) | NOT NULL |
| scene | VARCHAR(64) |  |
| rule_type | VARCHAR(16) | NOT NULL |
| expression | TEXT | NOT NULL |
| description | VARCHAR(256) |  |
| enabled | BOOLEAN | DEFAULT TRUE |
| priority | INT | DEFAULT 100 |
| version | INT | DEFAULT 1 |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| create_time | TIMESTAMP | DEFAULT NOW() |
| update_time | TIMESTAMP | DEFAULT NOW() |

### `sys_weight_profile`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(64) | PK |
| tenant_id | UUID |  |
| engine_type | VARCHAR(32) | NOT NULL |
| scene | VARCHAR(64) |  |
| version | INT | NOT NULL |
| weights | JSONB | NOT NULL |
| conditions | JSONB |  |
| active | BOOLEAN | DEFAULT FALSE |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| create_time | TIMESTAMP | DEFAULT NOW() |

### `sys_decision_experiment`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(64) | PK |
| engine_type | VARCHAR(32) | NOT NULL |
| name | VARCHAR(128) |  |
| status | VARCHAR(16) | DEFAULT 'DRAFT' |
| start_time | TIMESTAMP |  |
| end_time | TIMESTAMP |  |
| create_time | TIMESTAMP | DEFAULT NOW() |

### `sys_decision_variant`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(64) | PK |
| experiment_id | VARCHAR(64) | NOT NULL |
| name | VARCHAR(64) |  |
| traffic_percent | INT | NOT NULL |
| weight_profile_id | VARCHAR(64) |  |
| overrides | JSONB |  |

### `sys_decision_feedback`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(64) | PK |
| engine_type | VARCHAR(32) | NOT NULL |
| decision_id | VARCHAR(64) | NOT NULL |
| outcome | VARCHAR(16) | NOT NULL |
| metrics | JSONB |  |
| context | JSONB |  |
| create_time | TIMESTAMP | DEFAULT NOW() |

## outbox_event (1 tables)

### `outbox_event`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| event_type | VARCHAR(128) | NOT NULL |
| aggregate_type | VARCHAR(128) | NOT NULL |
| aggregate_id | VARCHAR(128) | NOT NULL |
| payload | JSONB | NOT NULL |
| tenant_id | UUID | NOT NULL |
| status | VARCHAR(20) | NOT NULL, DEFAULT 'PENDING' |
| retry_count | INTEGER | NOT NULL, DEFAULT 0 |
| max_retries | INTEGER | NOT NULL, DEFAULT 5 |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| published_at | TIMESTAMP |  |
| last_error | TEXT |  |
| next_retry_at | TIMESTAMP |  |

## dict_and_status (4 tables)

### `sys_dict_type`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| tenant_id | UUID |  |
| dict_code | VARCHAR(64) | NOT NULL |
| dict_name | VARCHAR(128) | NOT NULL |
| dict_name_en | VARCHAR(128) |  |
| description | VARCHAR(512) |  |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| is_system | BOOLEAN | NOT NULL, DEFAULT FALSE |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| create_by | VARCHAR(36) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| update_by | VARCHAR(36) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | VARCHAR(512) |  |

### `sys_dict_item`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| tenant_id | UUID |  |
| dict_type_id | VARCHAR(36) | NOT NULL |
| dict_code | VARCHAR(64) | NOT NULL |
| item_code | VARCHAR(64) | NOT NULL |
| item_name | VARCHAR(128) | NOT NULL |
| item_name_en | VARCHAR(128) |  |
| item_value | VARCHAR(256) |  |
| css_class | VARCHAR(128) |  |
| label_class | VARCHAR(64) |  |
| icon | VARCHAR(64) |  |
| color | VARCHAR(32) |  |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| is_default | BOOLEAN | NOT NULL, DEFAULT FALSE |
| status | SMALLINT | NOT NULL, DEFAULT 1 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| create_by | VARCHAR(36) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| update_by | VARCHAR(36) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | VARCHAR(512) |  |

### `sys_status_dict`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| tenant_id | UUID |  |
| biz_type | VARCHAR(32) | NOT NULL |
| status_code | VARCHAR(32) | NOT NULL |
| status_name | VARCHAR(64) | NOT NULL |
| status_name_en | VARCHAR(64) |  |
| color | VARCHAR(32) |  |
| icon | VARCHAR(64) |  |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| is_initial | BOOLEAN | NOT NULL, DEFAULT FALSE |
| is_terminal | BOOLEAN | NOT NULL, DEFAULT FALSE |
| is_cancellable | BOOLEAN | NOT NULL, DEFAULT FALSE |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| create_by | VARCHAR(36) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| update_by | VARCHAR(36) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | VARCHAR(512) |  |

### `sys_status_transition`

| Column | Type | Notes |
|--------|------|-------|
| id | VARCHAR(36) | PK |
| tenant_id | UUID |  |
| biz_type | VARCHAR(32) | NOT NULL |
| from_status | VARCHAR(32) | NOT NULL |
| to_status | VARCHAR(32) | NOT NULL |
| action_code | VARCHAR(64) | NOT NULL |
| action_name | VARCHAR(128) | NOT NULL |
| action_name_en | VARCHAR(128) |  |
| need_approval | BOOLEAN | NOT NULL, DEFAULT FALSE |
| enabled | BOOLEAN | NOT NULL, DEFAULT TRUE |
| condition_expression | VARCHAR(512) |  |
| pre_action | VARCHAR(256) |  |
| post_action | VARCHAR(256) |  |
| sort_order | INTEGER | NOT NULL, DEFAULT 0 |
| create_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| create_by | VARCHAR(36) |  |
| update_time | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| update_by | VARCHAR(36) |  |
| deleted | BOOLEAN | NOT NULL, DEFAULT FALSE |
| remark | VARCHAR(512) |  |

## ord_order_event (1 tables)

### `ord_order_event`

| Column | Type | Notes |
|--------|------|-------|
| id | BIGSERIAL | PK |
| tenant_id | UUID | NOT NULL |
| event_id | UUID | NOT NULL |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) |  |
| event_type | VARCHAR(64) | NOT NULL |
| event_data | TEXT | NOT NULL |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

## align_order_schema (1 tables)

### `ord_refund_item`

| Column | Type | Notes |
|--------|------|-------|
| id | UUID | PK, DEFAULT gen_random_uuid() |
| tenant_id | UUID | NOT NULL |
| refund_id | UUID | NOT NULL |
| refund_no | VARCHAR(128) | NOT NULL |
| order_id | UUID | NOT NULL |
| order_no | VARCHAR(128) | NOT NULL |
| order_item_id | UUID | NOT NULL |
| sku_id | UUID | NOT NULL |
| sku_code | VARCHAR(128) |  |
| sku_name | VARCHAR(256) | NOT NULL |
| quantity | INT | NOT NULL |
| refund_amount | DECIMAL(12, 2) | NOT NULL |
| remark | TEXT |  |
| create_time | TIMESTAMP | NOT NULL, DEFAULT NOW() |

---
**Total tables**: 187
