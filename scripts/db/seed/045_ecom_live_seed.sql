-- ======================================================================
-- 直播演示数据（ecom-live，db_order）
-- 依赖：043/044 权限种子；live_* 表由 ecom-live 的 Flyway V1 创建。
-- 版本：045
--
-- 数据范围（固定 ID，先删后插，可重复执行）：
--   直播间 2 个（1 个直播中、1 个已结束）
--   小黄车商品 3 条（商品 ID 与 038_ecom_mall_seed.sql 的展示位一致）
--   礼物 4 个（含 1 个已停用）
--   打赏 3 笔（2 笔已支付、1 笔待支付）
--   直播评价 3 条（2 条已通过、1 条待审核）
--   互动消息 3 条
--
-- 执行：
--   psql -h localhost -U admin -d db_order -v ON_ERROR_STOP=1 \
--        -f scripts/db/seed/045_ecom_live_seed.sql
-- ======================================================================

BEGIN;

DELETE FROM live_message WHERE id BETWEEN 930000000000000300 AND 930000000000000399;
DELETE FROM live_review  WHERE id BETWEEN 930000000000000300 AND 930000000000000399;
DELETE FROM live_tip     WHERE id BETWEEN 930000000000000300 AND 930000000000000399;
DELETE FROM live_gift    WHERE id BETWEEN 930000000000000300 AND 930000000000000399;
DELETE FROM live_product WHERE id BETWEEN 930000000000000300 AND 930000000000000399;
DELETE FROM live_room    WHERE id BETWEEN 930000000000000300 AND 930000000000000399;

INSERT INTO live_room (
    id, tenant_id, room_no, title, cover_url, description, anchor_id, anchor_name,
    status, scheduled_start_at, started_at, ended_at,
    viewer_count, peak_viewer_count, like_count, tip_total_amount, tip_count,
    rating_avg, review_count, replay_url, created_at, updated_at
) VALUES
    (930000000000000301, '019a0aee-0000-7000-8000-000000000002', 'LR-DEMO-001',
     'iPhone 15 Pro 直播专场', NULL, '自营数码直播间，讲解 iPhone 15 Pro 与配件，下单享 12 期免息。',
     '019a0aee-0000-7000-8000-000000000101', '自营数码',
     'LIVE', NOW() - INTERVAL '3 hours', NOW() - INTERVAL '2 hours', NULL,
     1280, 1560, 8600, 76.00, 2, 4.50, 2, NULL,
     NOW() - INTERVAL '4 days', NOW() - INTERVAL '2 hours'),
    (930000000000000302, '019a0aee-0000-7000-8000-000000000002', 'LR-DEMO-002',
     'MacBook Air M3 返校季', NULL, '轻薄本专场，教育优惠与以旧换新叠加讲解。',
     '019a0aee-0000-7000-8000-000000000102', '果链数码',
     'ENDED', NOW() - INTERVAL '3 days', NOW() - INTERVAL '3 days', NOW() - INTERVAL '3 days' + INTERVAL '2 hours',
     960, 1200, 4300, 0.00, 0, 0.00, 0,
     'https://cdn.example.com/live/replay/mba-m3.mp4',
     NOW() - INTERVAL '5 days', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO live_product (
    id, tenant_id, room_id, product_id, sku_id, product_name, sku_name, image_url,
    price, original_price, stock, sort_order, status, pinned, click_count, sold_count,
    created_at, updated_at
) VALUES
    (930000000000000311, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     101, 201, 'iPhone 15 Pro', '256GB 原色钛金属', 'https://cdn.example.com/p/iphone15pro-1.png',
     8999.00, 9999.00, 100, 1, 'ON_SHELF', TRUE, 320, 18,
     NOW() - INTERVAL '2 hours', NOW() - INTERVAL '20 minutes'),
    (930000000000000312, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     104, 207, 'AirPods Pro 2', 'USB-C 版', NULL,
     1899.00, 1999.00, 200, 2, 'ON_SHELF', FALSE, 180, 45,
     NOW() - INTERVAL '2 hours', NOW() - INTERVAL '1 hours'),
    (930000000000000313, '019a0aee-0000-7000-8000-000000000002', 930000000000000302,
     102, 203, 'MacBook Air M3', '13 英寸 16G/512G', 'https://cdn.example.com/p/mba-m3-1.png',
     8499.00, 8999.00, 50, 1, 'ON_SHELF', FALSE, 210, 12,
     NOW() - INTERVAL '3 days', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO live_gift (
    id, tenant_id, name, icon_url, price, currency, sort_order, enabled, created_at, updated_at
) VALUES
    (930000000000000321, '019a0aee-0000-7000-8000-000000000002', '小心心',
     'https://cdn.example.com/live/gift/heart.png', 1.00, 'CNY', 1, TRUE,
     NOW() - INTERVAL '30 days', NOW() - INTERVAL '30 days'),
    (930000000000000322, '019a0aee-0000-7000-8000-000000000002', '鲜花',
     'https://cdn.example.com/live/gift/flower.png', 5.00, 'CNY', 2, TRUE,
     NOW() - INTERVAL '30 days', NOW() - INTERVAL '30 days'),
    (930000000000000323, '019a0aee-0000-7000-8000-000000000002', '火箭',
     'https://cdn.example.com/live/gift/rocket.png', 66.00, 'CNY', 3, TRUE,
     NOW() - INTERVAL '30 days', NOW() - INTERVAL '30 days'),
    (930000000000000324, '019a0aee-0000-7000-8000-000000000002', '嘉年华',
     'https://cdn.example.com/live/gift/carnival.png', 520.00, 'CNY', 4, FALSE,
     NOW() - INTERVAL '30 days', NOW() - INTERVAL '10 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO live_tip (
    id, tenant_id, tip_no, room_id, gift_id, gift_name, user_id, quantity, amount,
    status, payment_no, payment_channel, transaction_id, idempotency_key, message,
    created_at, paid_at
) VALUES
    (930000000000000331, '019a0aee-0000-7000-8000-000000000002', 'LIVETIP-DEMO-001',
     930000000000000301, 930000000000000323, '火箭', '019a0aee-0000-7000-8000-000000000101',
     1, 66.00, 'PAID', 'PAY-DEMO-001', 'ALIPAY', 'TXN-DEMO-001', 'demo-tip-1',
     '主播讲得清楚，支持一下',
     NOW() - INTERVAL '70 minutes', NOW() - INTERVAL '68 minutes'),
    (930000000000000332, '019a0aee-0000-7000-8000-000000000002', 'LIVETIP-DEMO-002',
     930000000000000301, 930000000000000322, '鲜花', '019a0aee-0000-7000-8000-000000000102',
     2, 10.00, 'PAID', 'PAY-DEMO-002', 'WECHAT', 'TXN-DEMO-002', 'demo-tip-2',
     NULL,
     NOW() - INTERVAL '35 minutes', NOW() - INTERVAL '34 minutes'),
    (930000000000000333, '019a0aee-0000-7000-8000-000000000002', 'LIVETIP-DEMO-003',
     930000000000000301, 930000000000000321, '小心心', '019a0aee-0000-7000-8000-000000000103',
     1, 1.00, 'PENDING', 'PAY-DEMO-003', 'ALIPAY', NULL, 'demo-tip-3',
     NULL, NOW() - INTERVAL '5 minutes', NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO live_review (
    id, tenant_id, room_id, user_id, order_no, product_id, rating, content,
    images_json, is_anonymous, status, reject_reason, reply_content, replied_at, created_at
) VALUES
    (930000000000000341, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     '019a0aee-0000-7000-8000-000000000101', 'ORD-2026-1001', 101, 5,
     '讲解很细，钛金属手感确实轻，直播间价格比平时划算。',
     NULL, FALSE, 'APPROVED', NULL, '感谢支持，后续会继续争取更多直播专属价。',
     NOW() - INTERVAL '50 minutes', NOW() - INTERVAL '1 hours'),
    (930000000000000342, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     '019a0aee-0000-7000-8000-000000000102', 'ORD-2026-1002', 104, 4,
     '耳机降噪不错，希望下次多讲一下安卓兼容性。',
     NULL, TRUE, 'APPROVED', NULL, NULL, NULL,
     NOW() - INTERVAL '40 minutes'),
    (930000000000000343, '019a0aee-0000-7000-8000-000000000002', 930000000000000302,
     '019a0aee-0000-7000-8000-000000000103', 'ORD-2026-1003', 102, 5,
     '返校季优惠叠加后很合适，回放也方便补看。',
     NULL, FALSE, 'PENDING', NULL, NULL, NULL,
     NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO live_message (
    id, tenant_id, room_id, user_id, nickname, content, type, product_id, created_at
) VALUES
    (930000000000000351, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     '019a0aee-0000-7000-8000-000000000101', '张明', '主播讲一下原色钛金属和蓝色怎么选？',
     'CHAT', NULL, NOW() - INTERVAL '45 minutes'),
    (930000000000000352, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     '019a0aee-0000-7000-8000-000000000101', '系统', '打赏了 火箭 × 1',
     'GIFT', NULL, NOW() - INTERVAL '68 minutes'),
    (930000000000000353, '019a0aee-0000-7000-8000-000000000002', 930000000000000301,
     '019a0aee-0000-7000-8000-000000000102', '李丽', '这个价格含充电器吗？',
     'CHAT', 101, NOW() - INTERVAL '30 minutes')
ON CONFLICT (id) DO NOTHING;

COMMIT;
