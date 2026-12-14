-- ======================================================================
-- 电商层管理端权限登记（第二批：后台核对与只读查询）
-- 目标库：db_permission
-- 依赖：036_ecom_admin_permissions.sql（父菜单与既有电商权限码）
-- 版本：043（seed 目录，按 042_ecom_fulfillment_seed.sql 之后顺延）
--
-- 目的：
--   补上 036 遗漏的四个「后台需要、但当前只能靠买家自助接口」的读端点：
--     mall         —— 卖家分页（原 SellerController 只有入驻与按 ID 查询）
--     mall         —— 收藏/足迹的后台跨用户分页（自助端点强制仅本人，
--                     后台核对必须走独立命名空间 /api/v1/mall/member-activity/**）
--     order-center —— 订单明细分页（订单详情缺少商品行）
--
-- 幂等：
--   权限码唯一，固定 UUID v5 + ON CONFLICT 更新；可重复执行。
--
-- 执行：
--   psql -h localhost -U admin -d db_permission -v ON_ERROR_STOP=1 \
--        -f scripts/db/seed/043_ecom_admin_permissions_batch2.sql
-- ======================================================================

BEGIN;

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

INSERT INTO sys_permission (
    id, parent_id, permission_code, permission_name, permission_type,
    api_path, http_method, sort_order, visible, status,
    tenant_id, permission_scope, permission_level, risk_level,
    need_approval, need_two_factor, create_time, update_time, deleted
)
SELECT uuid_generate_v5(uuid_ns_url(), 'scm:perm:' || v.code),
       (SELECT p.id FROM sys_permission p WHERE p.permission_code = v.parent LIMIT 1),
       v.code, v.name, 3, v.api, v.method, v.sort_order,
       TRUE, 1,
       '019a0aee-0000-7000-8000-000000000002', 'TENANT', 1, v.risk,
       FALSE, FALSE, NOW(), NOW(), FALSE
FROM (VALUES
    -- 卖家管理
    ('mall:seller:page', '卖家-分页', 'menu:mall', '/api/v1/mall/sellers/page', 'GET', 111, 1),
    -- 收藏与浏览足迹（后台只读）
    ('mall:favorite:page', '商品收藏-后台分页', 'menu:mall', '/api/v1/mall/member-activity/favorites/page', 'GET', 112, 1),
    ('mall:history:page', '浏览足迹-后台分页', 'menu:mall', '/api/v1/mall/member-activity/history/page', 'GET', 113, 1),
    -- 订单明细
    ('order-center:item:list', '订单明细-列表', 'menu:order', '/api/v1/orders/{orderNo}/items', 'GET', 113, 1)
) AS v(code, name, parent, api, method, sort_order, risk)
ON CONFLICT (permission_code) DO UPDATE SET
    parent_id = EXCLUDED.parent_id,
    permission_name = EXCLUDED.permission_name,
    permission_type = 3,
    api_path = EXCLUDED.api_path,
    http_method = EXCLUDED.http_method,
    sort_order = EXCLUDED.sort_order,
    risk_level = EXCLUDED.risk_level,
    visible = TRUE,
    status = 1,
    tenant_id = EXCLUDED.tenant_id,
    permission_scope = EXCLUDED.permission_scope,
    update_time = NOW(),
    deleted = FALSE;

-- 角色绑定：SUPER_ADMIN / TENANT_ADMIN 全量
INSERT INTO sys_role_permission (id, role_id, permission_id, tenant_id, create_time)
SELECT uuid_generate_v5(uuid_ns_url(), 'scm:rp:' || r.role_code || ':' || p.permission_code),
       r.id, p.id, r.tenant_id, NOW()
FROM sys_role r
JOIN sys_permission p
  ON p.tenant_id = '019a0aee-0000-7000-8000-000000000002'
 AND p.status = 1
 AND NOT p.deleted
WHERE r.tenant_id = '019a0aee-0000-7000-8000-000000000002'
  AND r.role_code IN ('ROLE_SUPER_ADMIN', 'ROLE_TENANT_ADMIN')
  AND p.permission_code IN (
      'mall:seller:page',
      'mall:favorite:page',
      'mall:history:page',
      'order-center:item:list'
  )
ON CONFLICT (role_id, permission_id) DO NOTHING;

COMMIT;
