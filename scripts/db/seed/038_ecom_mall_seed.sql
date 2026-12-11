-- ======================================================================
-- 本地开发种子数据 038 — 电商商城（卖家、店铺、展示位、评价、回复、收藏、足迹、购物车）
-- 目标库：db_order（ecom-mall 复用 db_order）
--
-- 商品用电商域内的数值 ID（101..107）与 SKU ID（201..208）对齐：
-- mall_* 表的 product_id / sku_id 是 BIGINT，与 platform-product 的 UUID 主键
-- 不是同一套标识，商城前台展示位以本文件的数值 ID 与 ecom-search 文档对应。
-- 固定 ID + 先删后插，可重复执行。
-- ======================================================================
BEGIN;

ALTER TABLE mall_seller             ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_seller_shop        ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_product_display    ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_review             ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_review_reply       ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_favorite           ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_browsing_history   ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE mall_cart               ADD COLUMN IF NOT EXISTS tenant_id UUID;

DELETE FROM mall_cart             WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_favorite         WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_browsing_history WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_review_reply     WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_review           WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_product_display  WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_seller_shop      WHERE id BETWEEN 920000000000000301 AND 920000000000000399;
DELETE FROM mall_seller           WHERE id BETWEEN 920000000000000301 AND 920000000000000399;

INSERT INTO mall_seller (
    id, tenant_id, seller_name, seller_type, contact_name, contact_phone,
    license_no, license_image, status, created_at, updated_at
) VALUES
    (920000000000000301, '019a0aee-0000-7000-8000-000000000002', '自营旗舰店', 'SELF',
     '张三', '13800138000', '91110105MA01ABCD1X', NULL, 1,
     NOW() - INTERVAL '400 days', NOW() - INTERVAL '10 days'),
    (920000000000000302, '019a0aee-0000-7000-8000-000000000002', '果链数码专营店', 'ENTERPRISE',
     '李四', '13800138001', '91440300MA02EFGH2Y', NULL, 1,
     NOW() - INTERVAL '260 days', NOW() - INTERVAL '8 days'),
    (920000000000000303, '019a0aee-0000-7000-8000-000000000002', '极客配件小铺', 'INDIVIDUAL',
     '王五', '13800138002', '91510100MA03IJKL3Z', NULL, 1,
     NOW() - INTERVAL '120 days', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_seller_shop (
    id, tenant_id, seller_id, shop_name, shop_logo, shop_description,
    category_ids, status, created_at
) VALUES
    (920000000000000311, '019a0aee-0000-7000-8000-000000000002', 920000000000000301,
     '自营数码旗舰店', NULL, '官方直营，正品保障，全国联保', '[9201, 9202]'::jsonb, 1,
     NOW() - INTERVAL '400 days'),
    (920000000000000312, '019a0aee-0000-7000-8000-000000000002', 920000000000000302,
     'Apple 授权专营店', NULL, 'Apple 全系产品与官方配件', '[9201]'::jsonb, 1,
     NOW() - INTERVAL '260 days'),
    (920000000000000313, '019a0aee-0000-7000-8000-000000000002', 920000000000000303,
     '极客配件小铺', NULL, '耳机、充电与周边配件', '[9203]'::jsonb, 1,
     NOW() - INTERVAL '120 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_product_display (
    id, tenant_id, product_id, seller_id, title, subtitle, main_image,
    images_json, price_range, sales_count, review_count, rating, status, created_at
) VALUES
    (920000000000000321, '019a0aee-0000-7000-8000-000000000002', 101, 920000000000000301,
     'iPhone 15 Pro', 'A17 Pro 芯片，钛金属设计', NULL,
     '["https://cdn.example.com/p/iphone15pro-1.png","https://cdn.example.com/p/iphone15pro-2.png"]'::jsonb,
     '8999 - 10999', 36, 2, 4.50, 1, NOW() - INTERVAL '200 days'),
    (920000000000000322, '019a0aee-0000-7000-8000-000000000002', 102, 920000000000000302,
     'MacBook Air M3', 'M3 芯片，13 英寸轻薄本', NULL,
     '["https://cdn.example.com/p/mba-m3-1.png"]'::jsonb,
     '8499', 12, 1, 5.00, 1, NOW() - INTERVAL '180 days'),
    (920000000000000323, '019a0aee-0000-7000-8000-000000000002', 103, 920000000000000302,
     'Galaxy S24 Ultra', '2 亿像素影像旗舰', NULL, NULL,
     '6999', 18, 1, 4.00, 1, NOW() - INTERVAL '150 days'),
    (920000000000000324, '019a0aee-0000-7000-8000-000000000002', 104, 920000000000000303,
     'AirPods Pro 2', '主动降噪无线耳机', NULL, NULL,
     '1899', 25, 1, 5.00, 1, NOW() - INTERVAL '120 days'),
    (920000000000000325, '019a0aee-0000-7000-8000-000000000002', 105, 920000000000000302,
     '小米 14 Ultra', '徕卡光学全焦段四摄', NULL, NULL,
     '6499', 9, 0, 5.00, 0, NOW() - INTERVAL '100 days'),
    (920000000000000326, '019a0aee-0000-7000-8000-000000000002', 106, 920000000000000301,
     'ThinkPad X1 Carbon', '商务旗舰轻薄本', NULL, NULL,
     '12999', 6, 0, 5.00, 1, NOW() - INTERVAL '90 days'),
    (920000000000000327, '019a0aee-0000-7000-8000-000000000002', 107, 920000000000000301,
     'iPad Air 11', 'M2 芯片平板电脑', NULL, NULL,
     '4799', 14, 0, 5.00, 1, NOW() - INTERVAL '80 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_review (
    id, tenant_id, user_id, product_id, sku_id, order_no, rating, content,
    images_json, is_anonymous, status, created_at
) VALUES
    (920000000000000331, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     101, 201, 'ORD-2026-1001', 5, '手感很好，钛金属边框比想象中轻，拍照提升明显。', NULL, FALSE, 1,
     NOW() - INTERVAL '11 days'),
    (920000000000000332, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102',
     102, 203, 'ORD-2026-1002', 5, '续航一整天没问题，风扇依旧安静，值这个价。', NULL, FALSE, 1,
     NOW() - INTERVAL '10 days'),
    (920000000000000333, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103',
     103, 204, 'ORD-2026-1003', 4, '屏幕素质很高，就是机身偏重，单手操作略吃力。', NULL, FALSE, 1,
     NOW() - INTERVAL '9 days'),
    (920000000000000334, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104',
     104, 205, 'ORD-2026-1016', 5, '降噪很干净，通勤神器。', NULL, TRUE, 1,
     NOW() - INTERVAL '1 days'),
    (920000000000000335, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101',
     102, 203, 'ORD-2026-1017', 5, '第二次回购，家里一台公司一台。', NULL, FALSE, 1,
     NOW() - INTERVAL '1 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_review_reply (
    id, tenant_id, review_id, seller_id, content, created_at
) VALUES
    (920000000000000341, '019a0aee-0000-7000-8000-000000000002', 920000000000000331,
     920000000000000301, '感谢支持，使用中有任何问题可以随时联系官方客服。', NOW() - INTERVAL '10 days'),
    (920000000000000342, '019a0aee-0000-7000-8000-000000000002', 920000000000000332,
     920000000000000302, '感谢认可，M3 版本的能效表现确实是我们最推荐的原因之一。', NOW() - INTERVAL '9 days'),
    (920000000000000343, '019a0aee-0000-7000-8000-000000000002', 920000000000000333,
     920000000000000302, '感谢反馈，已把重量意见同步给品牌方，后续机型会持续优化。', NOW() - INTERVAL '8 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_favorite (
    id, tenant_id, user_id, product_id, created_at
) VALUES
    (920000000000000351, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101', 102, NOW() - INTERVAL '20 days'),
    (920000000000000352, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102', 101, NOW() - INTERVAL '16 days'),
    (920000000000000353, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103', 106, NOW() - INTERVAL '12 days'),
    (920000000000000354, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104', 104, NOW() - INTERVAL '5 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_browsing_history (
    id, tenant_id, user_id, product_id, category_id, created_at
) VALUES
    (920000000000000361, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101', 101, 9201, NOW() - INTERVAL '2 hours'),
    (920000000000000362, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101', 107, 9201, NOW() - INTERVAL '1 days'),
    (920000000000000363, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102', 102, 9202, NOW() - INTERVAL '3 hours'),
    (920000000000000364, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000103', 106, 9202, NOW() - INTERVAL '6 hours'),
    (920000000000000365, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104', 104, 9203, NOW() - INTERVAL '30 minutes'),
    (920000000000000366, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104', 103, 9201, NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO mall_cart (
    id, tenant_id, user_id, sku_id, product_id, quantity, selected, created_at, updated_at
) VALUES
    (920000000000000371, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000101', 203, 102, 1, TRUE, NOW() - INTERVAL '2 days', NOW() - INTERVAL '2 days'),
    (920000000000000372, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000102', 205, 104, 2, TRUE, NOW() - INTERVAL '1 days', NOW() - INTERVAL '1 days'),
    (920000000000000373, '019a0aee-0000-7000-8000-000000000002', '019a0aee-0000-7000-8000-000000000104', 208, 107, 1, FALSE, NOW() - INTERVAL '4 hours', NOW() - INTERVAL '4 hours')
ON CONFLICT (id) DO NOTHING;

COMMIT;
