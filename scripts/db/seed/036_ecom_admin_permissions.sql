-- ======================================================================
-- 电商层管理端端点权限登记（补齐 2026-12 空表实现新增的接口）
-- 目标库：db_permission
-- 依赖：002_rbac_permission.sql（菜单与既有 system:* 权限）、019/020（既有 API 目录）
-- 版本：036（seed 目录，按 035_agent_permissions.sql 之后顺延）
--
-- 目的：
--   为电商层本轮补齐的 23 张空表所对应的管理端接口登记 URL 权限，
--   让 ApiAccessControlFilter 在 fail-closed 模式下有目录可查：
--     mall         —— 卖家店铺、商品展示位
--     payment      —— 支付渠道配置、渠道对账（已移出 /api/v1/payments 命名空间）
--     order-center —— 订单支付记录、物流、状态流转、事件、拆单
--     fulfillment  —— 3PL 配置与委托单、代销配置与委托单、仓库路由规则
--
-- 为什么 promotion / mall 的部分端点不在本脚本内：
--   ApiAccessControlProperties 的豁免清单覆盖了整个 `/api/v1/promotions/**`、
--   `/api/v1/mall/reviews/**`、`/api/v1/members/**`、`/api/v1/mall/cart/**` 与
--   `/api/v1/payments/*`。豁免端点**不允许**挂 @PreAuthorize（CI 的
--   check_permission_annotation_drift.py 会把「注解打在豁免端点」判成 error），
--   所以套餐、阶梯价、推荐日志、A/B 实验、评价回复这些接口只保留 @AuditLog，
--   鉴权依赖登录态与 OwnershipGuard，与既有 CouponController 的口径一致。
--   支付渠道/对账因此改挂 `/api/v1/payment-channels`、`/api/v1/payment-reconciliations`：
--   既避开 `/api/v1/payments/*` 的豁免，也避免与既有 `/api/v1/payments/{id}/status`
--   这类模板产生运行时候选码重叠。
--
-- 不在本脚本内（用户自助端点，靠登录态 + OwnershipGuard，不能挂权限码）：
--   /api/v1/mall/favorites/**、/api/v1/mall/history/**、
--   /api/v1/mall/product-display/product/{productId}、
--   /api/v1/promotions/tiered-pricing/quote、/product/{productId}、
--   /api/v1/promotions/recommendations（POST）、/top、/ab-tests/{id}/assign、
--   /api/v1/fulfillments/routing-rules/resolve
--
-- 幂等：
--   permission_code 全局唯一，固定 UUID v5 + ON CONFLICT 更新；可重复执行。
--
-- 执行：
--   psql -h localhost -U admin -d db_permission -v ON_ERROR_STOP=1 \
--        -f scripts/db/seed/036_ecom_admin_permissions.sql
-- ======================================================================

BEGIN;

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ----------------------------------------------------------------------
-- 1. API 权限（每个 (api_path, http_method) 一条，权限码唯一）
-- ----------------------------------------------------------------------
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
    -- 卖家店铺
    ('mall:shop:page', '卖家店铺-分页', 'menu:mall', '/api/v1/mall/shops/page', 'GET', 101, 1),
    ('mall:shop:list-by-seller', '卖家店铺-按卖家列表', 'menu:mall', '/api/v1/mall/shops/seller/{sellerId}', 'GET', 102, 1),
    ('mall:shop:view', '卖家店铺-查看', 'menu:mall', '/api/v1/mall/shops/detail/{id}', 'GET', 103, 1),
    ('mall:shop:create', '卖家店铺-新建', 'menu:mall', '/api/v1/mall/shops', 'POST', 104, 3),
    ('mall:shop:update', '卖家店铺-修改', 'menu:mall', '/api/v1/mall/shops/{id}', 'PUT', 105, 3),
    ('mall:shop:delete', '卖家店铺-删除', 'menu:mall', '/api/v1/mall/shops/{id}', 'DELETE', 106, 4),
    -- 商品展示位
    ('mall:display:page', '商品展示位-分页', 'menu:mall', '/api/v1/mall/product-display/page', 'GET', 107, 1),
    ('mall:display:upsert', '商品展示位-维护', 'menu:mall', '/api/v1/mall/product-display', 'POST', 108, 2),
    ('mall:display:refresh-stats', '商品展示位-刷新聚合', 'menu:mall', '/api/v1/mall/product-display/stats/{productId}', 'POST', 109, 2),
    ('mall:display:delete', '商品展示位-删除', 'menu:mall', '/api/v1/mall/product-display/{id}', 'DELETE', 110, 3),
    -- 支付渠道配置
    ('payment:channel:page', '支付渠道-分页', 'menu:order:payment', '/api/v1/payment-channels/page', 'GET', 101, 1),
    ('payment:channel:view', '支付渠道-查看', 'menu:order:payment', '/api/v1/payment-channels/detail/{id}', 'GET', 102, 1),
    ('payment:channel:create', '支付渠道-新建', 'menu:order:payment', '/api/v1/payment-channels', 'POST', 103, 4),
    ('payment:channel:update', '支付渠道-修改', 'menu:order:payment', '/api/v1/payment-channels/{id}', 'PUT', 104, 4),
    ('payment:channel:delete', '支付渠道-删除', 'menu:order:payment', '/api/v1/payment-channels/{id}', 'DELETE', 105, 4),
    -- 支付对账
    ('payment:reconciliation:page', '支付对账-分页', 'menu:order:payment', '/api/v1/payment-reconciliations/page', 'GET', 106, 1),
    ('payment:reconciliation:list-by-date', '支付对账-按日期列表', 'menu:order:payment', '/api/v1/payment-reconciliations/date/{reconDate}', 'GET', 107, 1),
    ('payment:reconciliation:create', '支付对账-录入', 'menu:order:payment', '/api/v1/payment-reconciliations', 'POST', 108, 3),
    ('payment:reconciliation:delete', '支付对账-删除', 'menu:order:payment', '/api/v1/payment-reconciliations/{id}', 'DELETE', 109, 4),
    -- 订单中心子资源
    ('order-center:payment:list', '订单支付记录-列表', 'menu:order', '/api/v1/orders/{orderNo}/payments', 'GET', 101, 1),
    ('order-center:payment:record', '订单支付记录-登记', 'menu:order', '/api/v1/orders/{orderNo}/payments', 'POST', 102, 3),
    ('order-center:logistics:list', '订单物流-列表', 'menu:order', '/api/v1/orders/{orderNo}/logistics', 'GET', 103, 1),
    ('order-center:logistics:record', '订单物流-登记', 'menu:order', '/api/v1/orders/{orderNo}/logistics', 'POST', 104, 3),
    ('order-center:history:list', '订单状态流转-列表', 'menu:order', '/api/v1/orders/{orderNo}/history', 'GET', 105, 1),
    ('order-center:history:append', '订单状态流转-追加', 'menu:order', '/api/v1/orders/{orderNo}/history', 'POST', 106, 2),
    ('order-center:event:list', '订单事件-列表', 'menu:order', '/api/v1/orders/{orderNo}/events', 'GET', 107, 1),
    ('order-center:event:page', '订单事件-分页', 'menu:order', '/api/v1/orders/events/page', 'GET', 108, 1),
    ('order-center:event:append', '订单事件-追加', 'menu:order', '/api/v1/orders/{orderNo}/events', 'POST', 109, 2),
    ('order-center:split:list', '订单拆单-列表', 'menu:order', '/api/v1/orders/{orderNo}/splits', 'GET', 110, 1),
    ('order-center:split:page', '订单拆单-分页', 'menu:order', '/api/v1/orders/splits/page', 'GET', 111, 1),
    ('order-center:split:create', '订单拆单-登记', 'menu:order', '/api/v1/orders/{orderNo}/splits', 'POST', 112, 3),
    -- 3PL
    ('fulfillment:3pl:page-configs', '3PL配置-分页', 'menu:order', '/api/v1/fulfillments/3pl/configs/page', 'GET', 101, 1),
    ('fulfillment:3pl:create-config', '3PL配置-新建', 'menu:order', '/api/v1/fulfillments/3pl/configs', 'POST', 102, 4),
    ('fulfillment:3pl:update-config', '3PL配置-修改', 'menu:order', '/api/v1/fulfillments/3pl/configs/{id}', 'PUT', 103, 4),
    ('fulfillment:3pl:delete-config', '3PL配置-删除', 'menu:order', '/api/v1/fulfillments/3pl/configs/{id}', 'DELETE', 104, 4),
    ('fulfillment:3pl:page-orders', '3PL委托单-分页', 'menu:order', '/api/v1/fulfillments/3pl/orders/page', 'GET', 105, 1),
    ('fulfillment:3pl:create-order', '3PL委托单-登记', 'menu:order', '/api/v1/fulfillments/3pl/orders', 'POST', 106, 3),
    ('fulfillment:3pl:update-order', '3PL委托单-更新', 'menu:order', '/api/v1/fulfillments/3pl/orders/{id}', 'PUT', 119, 3),
    ('fulfillment:3pl:delete-order', '3PL委托单-删除', 'menu:order', '/api/v1/fulfillments/3pl/orders/{id}', 'DELETE', 120, 4),
    -- 代销直发
    ('fulfillment:dropship:page-configs', '代销配置-分页', 'menu:order', '/api/v1/fulfillments/dropship/configs/page', 'GET', 107, 1),
    ('fulfillment:dropship:create-config', '代销配置-新建', 'menu:order', '/api/v1/fulfillments/dropship/configs', 'POST', 108, 3),
    ('fulfillment:dropship:update-config', '代销配置-修改', 'menu:order', '/api/v1/fulfillments/dropship/configs/{id}', 'PUT', 109, 3),
    ('fulfillment:dropship:delete-config', '代销配置-删除', 'menu:order', '/api/v1/fulfillments/dropship/configs/{id}', 'DELETE', 110, 3),
    ('fulfillment:dropship:page-orders', '代销委托单-分页', 'menu:order', '/api/v1/fulfillments/dropship/orders/page', 'GET', 111, 1),
    ('fulfillment:dropship:create-order', '代销委托单-登记', 'menu:order', '/api/v1/fulfillments/dropship/orders', 'POST', 112, 3),
    ('fulfillment:dropship:update-order', '代销委托单-更新', 'menu:order', '/api/v1/fulfillments/dropship/orders/{id}', 'PUT', 121, 3),
    ('fulfillment:dropship:delete-order', '代销委托单-删除', 'menu:order', '/api/v1/fulfillments/dropship/orders/{id}', 'DELETE', 122, 4),
    -- 仓库路由规则
    ('fulfillment:routing:page', '路由规则-分页', 'menu:order', '/api/v1/fulfillments/routing-rules/page', 'GET', 113, 1),
    ('fulfillment:routing:list-active', '路由规则-生效列表', 'menu:order', '/api/v1/fulfillments/routing-rules/active', 'GET', 114, 1),
    ('fulfillment:routing:create', '路由规则-新建', 'menu:order', '/api/v1/fulfillments/routing-rules', 'POST', 115, 3),
    ('fulfillment:routing:update', '路由规则-修改', 'menu:order', '/api/v1/fulfillments/routing-rules/{id}', 'PUT', 116, 3),
    ('fulfillment:routing:delete', '路由规则-删除', 'menu:order', '/api/v1/fulfillments/routing-rules/{id}', 'DELETE', 117, 3),
    ('fulfillment:routing:resolve', '路由规则-试算', 'menu:order', '/api/v1/fulfillments/routing-rules/resolve', 'POST', 118, 1)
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

-- ----------------------------------------------------------------------
-- 2. 角色绑定：SUPER_ADMIN / TENANT_ADMIN 全量（本组均为租户内电商能力）
-- ----------------------------------------------------------------------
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
  AND (p.permission_code ~ '^(mall|payment|order-center|fulfillment):')
ON CONFLICT (role_id, permission_id) DO NOTHING;

COMMIT;
