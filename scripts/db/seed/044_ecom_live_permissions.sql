-- ======================================================================
-- 直播管理端端点权限登记（ecom-live）
-- 目标库：db_permission
-- 依赖：036/043（电商父菜单与既有权限码）
-- 版本：044（seed 目录，按 043_ecom_admin_permissions_batch2.sql 之后顺延）
--
-- 覆盖：
--   live:room:*     —— 直播间分页/详情/新建/修改/删除/开播/下播
--   live:product:*  —— 小黄车商品分页/上链接/修改/讲解/移除
--   live:gift:*     —— 礼物目录分页/新建/修改/删除
--   live:tip:page   —— 打赏流水分页
--   live:review:*   —— 直播评价分页/审核/回复/删除
--
-- 不在本脚本内（买家自助，靠登录态 + OwnershipGuard，不能挂权限码）：
--   /api/v1/live/rooms/*/detail、/view、/like、/messages、/reviews、/tips、/tips/rank、
--   /api/v1/live/tips/{tipNo}、/api/v1/live/live-products/{id}/click、
--   /api/v1/live/gift-catalog
-- 这些路径已加入 ApiAccessControlProperties.exemptPaths；管理端路径与它们不重叠。
-- 内部通道 /api/v1/live/tips/{tipNo}/paid 只认 ecom-payment 的服务间 HMAC 签名，
-- 登记在 internalSignaturePaths，不登记用户权限码。
-- 实时通道 Phase 1 同样不登记权限码：
--   POST /api/v1/live/rooms/{roomId}/ws-ticket（买家自助，需 JWT，登记在 exemptPaths，免权限码）；
--   POST /api/v1/live/rooms/{roomId}/messages/internal（服务间 HMAC 内部接口，无用户 JWT，
--   登记在 internalSignaturePaths + SecurityConfig permitAll，不登记权限码）。
--
-- 幂等：permission_code 全局唯一，固定 UUID v5 + ON CONFLICT 更新；可重复执行。
--
-- 执行：
--   psql -h localhost -U admin -d db_permission -v ON_ERROR_STOP=1 \
--        -f scripts/db/seed/044_ecom_live_permissions.sql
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
    -- 直播间
    ('live:room:page', '直播间-分页', 'menu:mall', '/api/v1/live/rooms/page', 'GET', 201, 1),
    ('live:room:view', '直播间-查看', 'menu:mall', '/api/v1/live/rooms/detail/{id}', 'GET', 202, 1),
    ('live:room:create', '直播间-新建', 'menu:mall', '/api/v1/live/rooms', 'POST', 203, 3),
    ('live:room:update', '直播间-修改', 'menu:mall', '/api/v1/live/rooms/{id}', 'PUT', 204, 3),
    ('live:room:delete', '直播间-删除', 'menu:mall', '/api/v1/live/rooms/{id}', 'DELETE', 205, 4),
    ('live:room:start', '直播间-开播', 'menu:mall', '/api/v1/live/rooms/{id}/start', 'POST', 206, 3),
    ('live:room:end', '直播间-下播', 'menu:mall', '/api/v1/live/rooms/{id}/end', 'POST', 207, 3),
    -- 小黄车商品链接
    ('live:product:page', '直播商品-分页', 'menu:mall', '/api/v1/live/rooms/{roomId}/products/page', 'GET', 208, 1),
    ('live:product:create', '直播商品-上链接', 'menu:mall', '/api/v1/live/rooms/{roomId}/products', 'POST', 209, 3),
    ('live:product:update', '直播商品-修改', 'menu:mall', '/api/v1/live/live-products/{id}', 'PUT', 210, 3),
    ('live:product:pin', '直播商品-讲解状态', 'menu:mall', '/api/v1/live/live-products/{id}/pin', 'POST', 211, 2),
    ('live:product:delete', '直播商品-移除', 'menu:mall', '/api/v1/live/live-products/{id}', 'DELETE', 212, 3),
    -- 礼物目录
    ('live:gift:page', '直播礼物-分页', 'menu:mall', '/api/v1/live/gifts/page', 'GET', 213, 1),
    ('live:gift:create', '直播礼物-新建', 'menu:mall', '/api/v1/live/gifts', 'POST', 214, 3),
    ('live:gift:update', '直播礼物-修改', 'menu:mall', '/api/v1/live/gifts/{id}', 'PUT', 215, 3),
    ('live:gift:delete', '直播礼物-删除', 'menu:mall', '/api/v1/live/gifts/{id}', 'DELETE', 216, 4),
    -- 打赏流水
    ('live:tip:page', '直播打赏-分页', 'menu:mall', '/api/v1/live/tips/page', 'GET', 217, 1),
    -- 直播评价
    ('live:review:page', '直播评价-分页', 'menu:mall', '/api/v1/live/reviews/page', 'GET', 218, 1),
    ('live:review:moderate', '直播评价-审核', 'menu:mall', '/api/v1/live/reviews/{id}/moderate', 'POST', 219, 3),
    ('live:review:reply', '直播评价-回复', 'menu:mall', '/api/v1/live/reviews/{id}/reply', 'POST', 220, 2),
    ('live:review:delete', '直播评价-删除', 'menu:mall', '/api/v1/live/reviews/{id}', 'DELETE', 221, 4)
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
-- 角色绑定：SUPER_ADMIN / TENANT_ADMIN 全量（直播均为租户内电商能力）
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
  AND (p.permission_code ~ '^(live):')
ON CONFLICT (role_id, permission_id) DO NOTHING;

COMMIT;
