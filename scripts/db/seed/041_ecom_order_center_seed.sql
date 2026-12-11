-- ======================================================================
-- 本地开发种子数据 041 — 电商订单中心（统一订单与子资源）
-- 目标库：db_order（ecom-order-center 复用 db_order）
--
-- oc_order 按 created_at 做 RANGE 分区，V1 只建了主表，这里先补当前月
-- 前后一个月的分区再插数据（与 012_order.sql 的做法一致），避免插到不存在的分区。
-- 同时补齐本轮新增的支付记录 / 物流 / 状态流转 / 事件 / 拆单。
-- 固定 ID + 先删后插，可重复执行。
-- ======================================================================
BEGIN;

ALTER TABLE oc_order                 ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE oc_order_item            ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE oc_order_payment         ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE oc_order_logistics       ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE oc_order_state_history   ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE oc_order_event           ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE oc_order_split           ADD COLUMN IF NOT EXISTS tenant_id UUID;

DO $$
DECLARE
    start_date DATE;
    end_date DATE;
    partition_name TEXT;
BEGIN
    FOR i IN -1..1 LOOP
        start_date := (date_trunc('month', CURRENT_DATE) + (i || ' months')::interval)::date;
        end_date := (start_date + INTERVAL '1 month')::date;
        partition_name := 'oc_order_p' || to_char(start_date, 'YYYYMM');
        EXECUTE format(
            'CREATE TABLE IF NOT EXISTS %I PARTITION OF oc_order FOR VALUES FROM (%L) TO (%L)',
            partition_name, start_date, end_date
        );
    END LOOP;
END $$;

DELETE FROM oc_order_split         WHERE id BETWEEN 920000000000000601 AND 920000000000000699;
DELETE FROM oc_order_event         WHERE id BETWEEN 920000000000000601 AND 920000000000000699;
DELETE FROM oc_order_state_history WHERE id BETWEEN 920000000000000601 AND 920000000000000699;
DELETE FROM oc_order_logistics     WHERE id BETWEEN 920000000000000601 AND 920000000000000699;
DELETE FROM oc_order_payment       WHERE id BETWEEN 920000000000000601 AND 920000000000000699;
DELETE FROM oc_order_item          WHERE id BETWEEN 920000000000000601 AND 920000000000000699;
DELETE FROM oc_order               WHERE id BETWEEN 920000000000000601 AND 920000000000000699;

INSERT INTO oc_order (
    id, tenant_id, order_no, parent_order_no, channel, order_type, user_id, seller_id,
    status, total_amount, discount_amount, payable_amount, paid_amount, shipping_fee,
    receiver_name, receiver_phone, receiver_address, remark, created_at, updated_at
) VALUES
    (920000000000000601, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', NULL, 'MALL', 'SALE',
     '019a0aee-0000-7000-8000-000000000101', 920000000000000301, 4, 9999.00, 100.00, 9899.00, 9899.00, 0.00,
     '张三', '13800138000', '北京市朝阳区三里屯SOHO A座 1001室', '尽快发货', NOW() - INTERVAL '13 days', NOW() - INTERVAL '10 days'),
    (920000000000000602, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2002', NULL, 'MALL', 'SALE',
     '019a0aee-0000-7000-8000-000000000102', 920000000000000302, 4, 8499.00, 0.00, 8499.00, 8499.00, 0.00,
     '李四', '13800138001', '广东省广州市天河区珠江新城 B 座 2201室', NULL, NOW() - INTERVAL '13 days', NOW() - INTERVAL '9 days'),
    (920000000000000603, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2003', NULL, 'MINIAPP', 'SALE',
     '019a0aee-0000-7000-8000-000000000103', 920000000000000302, 2, 6999.00, 120.00, 6879.00, 6879.00, 0.00,
     '王五', '13800138002', '四川省成都市高新区天府三街 88 号', '工作日送达', NOW() - INTERVAL '12 days', NOW() - INTERVAL '11 days'),
    (920000000000000604, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2004', NULL, 'MALL', 'SALE',
     '019a0aee-0000-7000-8000-000000000104', 920000000000000303, 1, 1899.00, 0.00, 1899.00, 1899.00, 0.00,
     '赵六', '13800138003', '湖北省武汉市洪山区光谷大道 100 号', NULL, NOW() - INTERVAL '2 days', NOW() - INTERVAL '2 days')
ON CONFLICT DO NOTHING;

INSERT INTO oc_order_item (
    id, tenant_id, order_no, product_id, sku_id, product_name, sku_name,
    price, quantity, discount_amount, payable_amount, seller_id, status, created_at
) VALUES
    (920000000000000611, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 101, 201,
     'iPhone 15 Pro', 'iPhone 15 Pro 128G', 9999.00, 1, 100.00, 9899.00, 920000000000000301, 1, NOW() - INTERVAL '13 days'),
    (920000000000000612, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2002', 102, 203,
     'MacBook Air M3', 'MacBook Air M3 256G', 8499.00, 1, 0.00, 8499.00, 920000000000000302, 1, NOW() - INTERVAL '13 days'),
    (920000000000000613, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2003', 103, 204,
     'Galaxy S24 Ultra', 'Galaxy S24 Ultra 512G', 6999.00, 1, 120.00, 6879.00, 920000000000000302, 1, NOW() - INTERVAL '12 days'),
    (920000000000000614, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2004', 104, 205,
     'AirPods Pro 2', 'AirPods Pro 2', 1899.00, 1, 0.00, 1899.00, 920000000000000303, 1, NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO oc_order_payment (
    id, tenant_id, order_no, payment_no, payment_method, amount, status, paid_at, created_at
) VALUES
    (920000000000000621, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'PAY-2026-1001', 'ALIPAY', 9899.00, 2, NOW() - INTERVAL '13 days', NOW() - INTERVAL '13 days'),
    (920000000000000622, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2002', 'PAY-2026-1002', 'WECHAT', 8499.00, 2, NOW() - INTERVAL '13 days', NOW() - INTERVAL '13 days'),
    (920000000000000623, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2003', 'PAY-2026-1003', 'UNIONPAY', 6879.00, 2, NOW() - INTERVAL '12 days', NOW() - INTERVAL '12 days'),
    (920000000000000624, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2004', 'PAY-2026-1016', 'WECHAT', 1899.00, 2, NOW() - INTERVAL '2 days', NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO oc_order_logistics (
    id, tenant_id, order_no, logistics_no, carrier, tracking_no, status,
    shipped_at, delivered_at, created_at
) VALUES
    (920000000000000631, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'LG-2026-2001', 'SF', 'SF1234567890', 3,
     NOW() - INTERVAL '12 days', NOW() - INTERVAL '10 days', NOW() - INTERVAL '12 days'),
    (920000000000000632, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2002', 'LG-2026-2002', 'JD', 'JD9876543210', 3,
     NOW() - INTERVAL '12 days', NOW() - INTERVAL '9 days', NOW() - INTERVAL '12 days'),
    (920000000000000633, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2003', 'LG-2026-2003', 'ZTO', 'ZTO5566778899', 2,
     NOW() - INTERVAL '11 days', NULL, NOW() - INTERVAL '11 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO oc_order_state_history (
    id, tenant_id, order_no, from_state, to_state, operator, reason, created_at
) VALUES
    (920000000000000641, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'CREATED', 'PAID', 'system', '支付成功', NOW() - INTERVAL '13 days'),
    (920000000000000642, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'PAID', 'SHIPPED', 'system', '仓库发货', NOW() - INTERVAL '12 days'),
    (920000000000000643, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'SHIPPED', 'COMPLETED', 'system', '买家确认收货', NOW() - INTERVAL '10 days'),
    (920000000000000644, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2003', 'CREATED', 'PAID', 'system', '支付成功', NOW() - INTERVAL '12 days'),
    (920000000000000645, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2003', 'PAID', 'SHIPPED', 'system', '仓库发货', NOW() - INTERVAL '11 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO oc_order_event (
    id, tenant_id, event_id, order_no, event_type, event_data_json, version, created_at
) VALUES
    (920000000000000651, '019a0aee-0000-7000-8000-000000000002', 'EV-2026-2001-CREATED', 'OC-2026-2001',
     'ORDER_CREATED', '{"channel":"MALL","amount":9999}'::jsonb, 1, NOW() - INTERVAL '13 days'),
    (920000000000000652, '019a0aee-0000-7000-8000-000000000002', 'EV-2026-2001-PAID', 'OC-2026-2001',
     'ORDER_PAID', '{"paymentNo":"PAY-2026-1001"}'::jsonb, 2, NOW() - INTERVAL '13 days'),
    (920000000000000653, '019a0aee-0000-7000-8000-000000000002', 'EV-2026-2001-SHIPPED', 'OC-2026-2001',
     'ORDER_SHIPPED', '{"carrier":"SF","trackingNo":"SF1234567890"}'::jsonb, 3, NOW() - INTERVAL '12 days'),
    (920000000000000654, '019a0aee-0000-7000-8000-000000000002', 'EV-2026-2003-CREATED', 'OC-2026-2003',
     'ORDER_CREATED', '{"channel":"MINIAPP","amount":6999}'::jsonb, 1, NOW() - INTERVAL '12 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO oc_order_split (
    id, tenant_id, parent_order_no, child_order_no, split_type, split_reason, created_at
) VALUES
    (920000000000000661, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'OC-2026-2001-A',
     'WAREHOUSE', '按仓库拆分：主机与配件分仓', NOW() - INTERVAL '12 days'),
    (920000000000000662, '019a0aee-0000-7000-8000-000000000002', 'OC-2026-2001', 'OC-2026-2001-B',
     'WAREHOUSE', '按仓库拆分：配件仓直发', NOW() - INTERVAL '12 days')
ON CONFLICT (id) DO NOTHING;

COMMIT;
