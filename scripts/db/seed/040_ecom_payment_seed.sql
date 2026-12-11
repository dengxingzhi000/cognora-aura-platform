-- ======================================================================
-- 本地开发种子数据 040 — 电商支付（渠道配置、支付单、退款、对账）
-- 目标库：db_finance（ecom-payment 复用 db_finance）
--
-- 覆盖「支付单」「退款单」两个既有页面，以及本轮新增的「渠道配置」「支付对账」。
-- 渠道密钥写的是占位值：真实密钥只能通过渠道配置接口写入，种子不落库明文。
-- 固定 ID + 先删后插，可重复执行。
-- ======================================================================
BEGIN;

ALTER TABLE pay_channel_config  ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE pay_payment_order   ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE pay_refund          ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE pay_reconciliation  ADD COLUMN IF NOT EXISTS tenant_id UUID;

DELETE FROM pay_reconciliation  WHERE id BETWEEN 920000000000000501 AND 920000000000000599;
DELETE FROM pay_refund          WHERE id BETWEEN 920000000000000501 AND 920000000000000599;
DELETE FROM pay_payment_order   WHERE id BETWEEN 920000000000000501 AND 920000000000000599;
DELETE FROM pay_channel_config  WHERE id BETWEEN 920000000000000501 AND 920000000000000599;

INSERT INTO pay_channel_config (
    id, tenant_id, channel_name, channel_type, app_id, app_secret, merchant_id,
    private_key, public_key, callback_url, status, created_at
) VALUES
    (920000000000000501, '019a0aee-0000-7000-8000-000000000002', 'ALIPAY', 'ALIPAY',
     '2021000000000001', 'SEED-PLACEHOLDER-SECRET', '2088000000000001', NULL, NULL,
     'https://api.example.com/ecom-payment/api/v1/payments/callback/alipay', 1, NOW() - INTERVAL '180 days'),
    (920000000000000502, '019a0aee-0000-7000-8000-000000000002', 'WECHAT', 'WECHAT_PAY',
     'wx0000000000000001', 'SEED-PLACEHOLDER-SECRET', '1600000001', NULL, NULL,
     'https://api.example.com/ecom-payment/api/v1/payments/callback/wechat', 1, NOW() - INTERVAL '180 days'),
    (920000000000000503, '019a0aee-0000-7000-8000-000000000002', 'UNIONPAY', 'UNIONPAY',
     'UP0000000001', 'SEED-PLACEHOLDER-SECRET', '898110000000001', NULL, NULL,
     'https://api.example.com/ecom-payment/api/v1/payments/callback/unionpay', 0, NOW() - INTERVAL '90 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO pay_payment_order (
    id, tenant_id, payment_no, order_no, user_id, amount, currency, payment_method,
    payment_channel, status, paid_at, callback_url, notify_url, created_at, updated_at
) VALUES
    (920000000000000511, '019a0aee-0000-7000-8000-000000000002', 'PAY-2026-1001', 'ORD-2026-1001',
     '019a0aee-0000-7000-8000-000000000101', 9999.00, 'CNY', 'ALIPAY', 'ALIPAY', 2,
     NOW() - INTERVAL '13 days', NULL, NULL, NOW() - INTERVAL '13 days', NOW() - INTERVAL '13 days'),
    (920000000000000512, '019a0aee-0000-7000-8000-000000000002', 'PAY-2026-1002', 'ORD-2026-1002',
     '019a0aee-0000-7000-8000-000000000102', 8499.00, 'CNY', 'WECHAT', 'WECHAT', 2,
     NOW() - INTERVAL '13 days', NULL, NULL, NOW() - INTERVAL '13 days', NOW() - INTERVAL '13 days'),
    (920000000000000513, '019a0aee-0000-7000-8000-000000000002', 'PAY-2026-1003', 'ORD-2026-1003',
     '019a0aee-0000-7000-8000-000000000103', 6999.00, 'CNY', 'UNIONPAY', 'UNIONPAY', 2,
     NOW() - INTERVAL '12 days', NULL, NULL, NOW() - INTERVAL '12 days', NOW() - INTERVAL '12 days'),
    (920000000000000514, '019a0aee-0000-7000-8000-000000000002', 'PAY-2026-1016', 'ORD-2026-1016',
     '019a0aee-0000-7000-8000-000000000104', 1899.00, 'CNY', 'WECHAT', 'WECHAT', 2,
     NOW() - INTERVAL '2 days', NULL, NULL, NOW() - INTERVAL '2 days', NOW() - INTERVAL '2 days'),
    (920000000000000515, '019a0aee-0000-7000-8000-000000000002', 'PAY-2026-1020', 'ORD-2026-1020',
     '019a0aee-0000-7000-8000-000000000101', 4799.00, 'CNY', 'ALIPAY', 'ALIPAY', 1,
     NULL, NULL, NULL, NOW() - INTERVAL '3 hours', NOW() - INTERVAL '3 hours'),
    (920000000000000516, '019a0aee-0000-7000-8000-000000000002', 'PAY-2026-1023', 'ORD-2026-1023',
     '019a0aee-0000-7000-8000-000000000103', 12999.00, 'CNY', 'ALIPAY', 'ALIPAY', 3,
     NULL, NULL, NULL, NOW() - INTERVAL '6 hours', NOW() - INTERVAL '5 hours')
ON CONFLICT (id) DO NOTHING;

INSERT INTO pay_refund (
    id, tenant_id, refund_no, payment_no, order_no, user_id, refund_amount,
    refund_reason, status, refunded_at, created_at, updated_at
) VALUES
    (920000000000000521, '019a0aee-0000-7000-8000-000000000002', 'RF-2026-1001', 'PAY-2026-1003', 'ORD-2026-1003',
     '019a0aee-0000-7000-8000-000000000103', 6999.00, '商品与描述不符，申请退款', 3,
     NOW() - INTERVAL '10 days', NOW() - INTERVAL '11 days', NOW() - INTERVAL '10 days'),
    (920000000000000522, '019a0aee-0000-7000-8000-000000000002', 'RF-2026-1002', 'PAY-2026-1001', 'ORD-2026-1001',
     '019a0aee-0000-7000-8000-000000000101', 300.00, '价保补差', 1,
     NULL, NOW() - INTERVAL '1 days', NOW() - INTERVAL '1 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO pay_reconciliation (
    id, tenant_id, recon_date, channel, total_count, total_amount, success_count,
    success_amount, diff_count, diff_amount, status, created_at
) VALUES
    (920000000000000531, '019a0aee-0000-7000-8000-000000000002', CURRENT_DATE - 1, 'ALIPAY',
     120, 486200.00, 119, 481400.00, 1, 4800.00, 1, NOW() - INTERVAL '20 hours'),
    (920000000000000532, '019a0aee-0000-7000-8000-000000000002', CURRENT_DATE - 1, 'WECHAT',
     96, 312800.00, 96, 312800.00, 0, 0.00, 1, NOW() - INTERVAL '20 hours'),
    (920000000000000533, '019a0aee-0000-7000-8000-000000000002', CURRENT_DATE - 1, 'UNIONPAY',
     18, 65400.00, 17, 60100.00, 1, 5300.00, 2, NOW() - INTERVAL '20 hours')
ON CONFLICT (id) DO NOTHING;

COMMIT;
