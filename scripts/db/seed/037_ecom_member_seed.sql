-- ======================================================================
-- 本地开发种子数据 037 — 电商会员（会员、地址、积分流水、标签）
-- 目标库：db_user（ecom-member 复用 db_user，没有独立 db_member）
--
-- 会员等级由 ecom-member 的 Flyway V1 预置（1..5），这里只补会员主体数据，
-- 与 012_order.sql 的四个下单用户（张三/李四/王五/赵六）对齐。
-- 固定 ID + 先删后插，可重复执行。
-- ======================================================================
BEGIN;

ALTER TABLE mem_member             ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mem_member_address     ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mem_member_points_log  ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mem_member_tag         ADD COLUMN IF NOT EXISTS tenant_id UUID;

DELETE FROM mem_member_tag        WHERE id BETWEEN 920000000000000201 AND 920000000000000299;
DELETE FROM mem_member_points_log WHERE id BETWEEN 920000000000000201 AND 920000000000000299;
DELETE FROM mem_member_address    WHERE id BETWEEN 920000000000000201 AND 920000000000000299;
DELETE FROM mem_member            WHERE id BETWEEN 920000000000000201 AND 920000000000000299;

INSERT INTO mem_member (
    id, tenant_id, user_id, member_no, nickname, avatar, gender, birthday,
    member_level, points, total_spent, status, created_at, updated_at
) VALUES
    (920000000000000201, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     'MEM0001', '张三', NULL, 1, '1990-04-12', 3, 6800, 48296.00, 1,
     NOW() - INTERVAL '180 days', NOW() - INTERVAL '2 days'),
    (920000000000000202, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102',
     'MEM0002', '李四', NULL, 2, '1992-09-03', 2, 2350, 21397.00, 1,
     NOW() - INTERVAL '150 days', NOW() - INTERVAL '5 days'),
    (920000000000000203, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103',
     'MEM0003', '王五', NULL, 1, '1988-12-25', 4, 21500, 64238.00, 1,
     NOW() - INTERVAL '320 days', NOW() - INTERVAL '1 days'),
    (920000000000000204, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104',
     'MEM0004', '赵六', NULL, 2, '1995-06-18', 1, 420, 3798.00, 1,
     NOW() - INTERVAL '60 days', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mem_member_address (
    id, tenant_id, user_id, receiver_name, phone, province, city, district,
    detail_address, is_default, created_at
) VALUES
    (920000000000000211, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     '张三', '13800138000', '北京市', '北京市', '朝阳区', '三里屯SOHO A座 1001室', TRUE,
     NOW() - INTERVAL '170 days'),
    (920000000000000212, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102',
     '李四', '13800138001', '广东省', '广州市', '天河区', '珠江新城 B 座 2201室', TRUE,
     NOW() - INTERVAL '140 days'),
    (920000000000000213, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103',
     '王五', '13800138002', '四川省', '成都市', '高新区', '天府三街 88 号', TRUE,
     NOW() - INTERVAL '300 days'),
    (920000000000000214, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104',
     '赵六', '13800138003', '湖北省', '武汉市', '洪山区', '光谷大道 100 号', TRUE,
     NOW() - INTERVAL '55 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mem_member_points_log (
    id, tenant_id, user_id, points, type, source, order_no, description, created_at
) VALUES
    (920000000000000221, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     999, 'EARN', 'ORDER', 'ORD-2026-1001', '订单消费返积分', NOW() - INTERVAL '13 days'),
    (920000000000000222, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     -2000, 'REDEEM', 'COUPON', NULL, '积分兑换 200 元优惠券', NOW() - INTERVAL '9 days'),
    (920000000000000223, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102',
     849, 'EARN', 'ORDER', 'ORD-2026-1002', '订单消费返积分', NOW() - INTERVAL '13 days'),
    (920000000000000224, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103',
     699, 'EARN', 'ORDER', 'ORD-2026-1003', '订单消费返积分', NOW() - INTERVAL '12 days'),
    (920000000000000225, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103',
     500, 'ADJUST', 'MANUAL', NULL, '大客户回访补偿积分', NOW() - INTERVAL '4 days'),
    (920000000000000226, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104',
     189, 'EARN', 'ORDER', 'ORD-2026-1016', '订单消费返积分', NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mem_member_tag (
    id, tenant_id, user_id, tag_name, tag_type, created_at
) VALUES
    (920000000000000231, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     '高价值客户', 'VALUE', NOW() - INTERVAL '30 days'),
    (920000000000000232, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     '3C 爱好者', 'INTEREST', NOW() - INTERVAL '30 days'),
    (920000000000000233, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102',
     '价格敏感', 'BEHAVIOR', NOW() - INTERVAL '20 days'),
    (920000000000000234, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103',
     '低频高客单', 'BEHAVIOR', NOW() - INTERVAL '20 days'),
    (920000000000000235, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104',
     '新客', 'LIFECYCLE', NOW() - INTERVAL '55 days')
ON CONFLICT (id) DO NOTHING;

COMMIT;
