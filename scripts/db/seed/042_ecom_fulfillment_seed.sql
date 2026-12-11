-- ======================================================================
-- 本地开发种子数据 042 — 电商履约（履约单、明细、轨迹、3PL、代销、路由规则）
-- 目标库：db_warehouse（ecom-fulfillment 复用 db_warehouse）
--
-- 覆盖「履约单」「物流跟踪」两个既有页面，以及本轮新增的 3PL / 代销 / 路由规则。
-- 3PL 与代销的密钥字段写占位值，真实凭据只能通过接口写入。
-- 固定 ID + 先删后插，可重复执行。
-- ======================================================================
BEGIN;

ALTER TABLE ful_fulfillment_order  ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_fulfillment_item   ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_tracking           ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_3pl_config         ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_3pl_order          ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_dropship_config    ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_dropship_order     ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE ful_routing_rule       ADD COLUMN IF NOT EXISTS tenant_id UUID;

DELETE FROM ful_routing_rule       WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_dropship_order     WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_dropship_config    WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_3pl_order          WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_3pl_config         WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_tracking           WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_fulfillment_item   WHERE id BETWEEN 920000000000000701 AND 920000000000000799;
DELETE FROM ful_fulfillment_order  WHERE id BETWEEN 920000000000000701 AND 920000000000000799;

INSERT INTO ful_fulfillment_order (
    id, tenant_id, fulfillment_no, order_no, user_id, status, fulfillment_type,
    warehouse_id, shipping_method, receiver_name, receiver_phone, receiver_address,
    total_items, total_weight, shipping_fee, created_at, updated_at
) VALUES
    (920000000000000701, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3001', 'OC-2026-2001',
     '019a0aee-0000-7000-8000-000000000101', 6, 'STANDARD', 1, 'SF',
     '张三', '13800138000', '北京市朝阳区三里屯SOHO A座 1001室', 1, 0.19, 0.00,
     NOW() - INTERVAL '12 days', NOW() - INTERVAL '10 days'),
    (920000000000000702, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3002', 'OC-2026-2002',
     '019a0aee-0000-7000-8000-000000000102', 6, 'STANDARD', 1, 'JD',
     '李四', '13800138001', '广东省广州市天河区珠江新城 B 座 2201室', 1, 1.24, 0.00,
     NOW() - INTERVAL '12 days', NOW() - INTERVAL '9 days'),
    (920000000000000703, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3003', 'OC-2026-2003',
     '019a0aee-0000-7000-8000-000000000103', 4, 'STANDARD', 2, 'ZTO',
     '王五', '13800138002', '四川省成都市高新区天府三街 88 号', 1, 0.23, 0.00,
     NOW() - INTERVAL '11 days', NOW() - INTERVAL '11 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_fulfillment_item (
    id, tenant_id, fulfillment_no, order_item_id, sku_id, product_name, quantity,
    picked_quantity, packed_quantity, status, created_at
) VALUES
    (920000000000000711, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3001', 920000000000000611, 201,
     'iPhone 15 Pro 128G', 1, 1, 1, 1, NOW() - INTERVAL '12 days'),
    (920000000000000712, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3002', 920000000000000612, 203,
     'MacBook Air M3 256G', 1, 1, 1, 1, NOW() - INTERVAL '12 days'),
    (920000000000000713, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3003', 920000000000000613, 204,
     'Galaxy S24 Ultra 512G', 1, 1, 0, 1, NOW() - INTERVAL '11 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_tracking (
    id, tenant_id, fulfillment_no, tracking_no, carrier, status, location, description,
    event_time, created_at
) VALUES
    (920000000000000721, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3001', 'SF1234567890', 'SF',
     'SHIPPED', '北京市朝阳区', '快件已从北京朝阳集散中心发出', NOW() - INTERVAL '12 days', NOW() - INTERVAL '12 days'),
    (920000000000000722, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3001', 'SF1234567890', 'SF',
     'DELIVERED', '北京市朝阳区三里屯', '快件已签收，签收人：本人', NOW() - INTERVAL '10 days', NOW() - INTERVAL '10 days'),
    (920000000000000723, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3002', 'JD9876543210', 'JD',
     'SHIPPED', '广州市天河区', '包裹已到达广州天河营业部', NOW() - INTERVAL '12 days', NOW() - INTERVAL '12 days'),
    (920000000000000724, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3002', 'JD9876543210', 'JD',
     'DELIVERED', '广州市天河区珠江新城', '包裹已签收', NOW() - INTERVAL '9 days', NOW() - INTERVAL '9 days'),
    (920000000000000725, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3003', 'ZTO5566778899', 'ZTO',
     'IN_TRANSIT', '成都市高新区', '快件运输中，预计次日送达', NOW() - INTERVAL '11 days', NOW() - INTERVAL '11 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_3pl_config (
    id, tenant_id, provider_name, provider_type, api_url, api_key, api_secret,
    supported_services, status, created_at
) VALUES
    (920000000000000731, '019a0aee-0000-7000-8000-000000000002', '顺丰供应链', 'SF_3PL',
     'https://open.example.com/sf', 'SF-SEED-KEY', 'SEED-PLACEHOLDER-SECRET',
     '["STORAGE","PICK_PACK","DELIVERY"]'::jsonb, 1, NOW() - INTERVAL '150 days'),
    (920000000000000732, '019a0aee-0000-7000-8000-000000000002', '京东仓配', 'JD_3PL',
     'https://open.example.com/jd', 'JD-SEED-KEY', 'SEED-PLACEHOLDER-SECRET',
     '["STORAGE","PICK_PACK"]'::jsonb, 1, NOW() - INTERVAL '120 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_3pl_order (
    id, tenant_id, fulfillment_no, provider_id, provider_order_no, service_type,
    estimated_fee, actual_fee, status, created_at, updated_at
) VALUES
    (920000000000000741, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3001', 920000000000000731,
     'SF3PL-3001', 'DELIVERY', 22.00, 22.00, 3, NOW() - INTERVAL '12 days', NOW() - INTERVAL '10 days'),
    (920000000000000742, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3002', 920000000000000732,
     'JD3PL-3002', 'PICK_PACK', 18.50, 18.50, 3, NOW() - INTERVAL '12 days', NOW() - INTERVAL '9 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_dropship_config (
    id, tenant_id, supplier_id, product_id, min_quantity, lead_time, shipping_method,
    status, created_at
) VALUES
    (920000000000000751, '019a0aee-0000-7000-8000-000000000002', 920000000000000303, 104, 5, 2, 'ZTO', 1,
     NOW() - INTERVAL '60 days'),
    (920000000000000752, '019a0aee-0000-7000-8000-000000000002', 920000000000000303, 107, 10, 3, 'ZTO', 1,
     NOW() - INTERVAL '45 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_dropship_order (
    id, tenant_id, fulfillment_no, supplier_id, supplier_order_no, status, created_at, updated_at
) VALUES
    (920000000000000761, '019a0aee-0000-7000-8000-000000000002', 'FUL-2026-3003', 920000000000000303,
     'DS-3003', 2, NOW() - INTERVAL '11 days', NOW() - INTERVAL '11 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO ful_routing_rule (
    id, tenant_id, rule_name, rule_type, conditions_json, priority, warehouse_id, status, created_at
) VALUES
    (920000000000000771, '019a0aee-0000-7000-8000-000000000002', '华北订单走北京仓', 'REGION',
     '{"province": ["北京市", "天津市", "河北省"]}'::jsonb, 10, 1, 1, NOW() - INTERVAL '90 days'),
    (920000000000000772, '019a0aee-0000-7000-8000-000000000002', '华南订单走广州仓', 'REGION',
     '{"province": ["广东省", "广西壮族自治区", "海南省"]}'::jsonb, 20, 2, 1, NOW() - INTERVAL '90 days'),
    (920000000000000773, '019a0aee-0000-7000-8000-000000000002', '大件商品走中心仓', 'WEIGHT',
     '{"minWeight": 5}'::jsonb, 30, 1, 0, NOW() - INTERVAL '60 days')
ON CONFLICT (id) DO NOTHING;

COMMIT;
