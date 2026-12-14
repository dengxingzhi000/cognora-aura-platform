-- V1__create_live_tables.sql
-- 电商直播域：直播间、商品链接（小黄车）、礼物、打赏流水、直播评价、互动消息。
-- 与 ecom-mall / ecom-order-center 共用 db_order，Flyway 历史表为 flyway_history_live。

CREATE TABLE IF NOT EXISTS live_room (
    id BIGINT PRIMARY KEY,
    tenant_id UUID NOT NULL DEFAULT gen_random_uuid(),
    room_no VARCHAR(64) NOT NULL,
    title VARCHAR(256) NOT NULL,
    cover_url VARCHAR(512),
    description TEXT,
    anchor_id VARCHAR(64) NOT NULL,
    anchor_name VARCHAR(64),
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    scheduled_start_at TIMESTAMP,
    started_at TIMESTAMP,
    ended_at TIMESTAMP,
    viewer_count INT NOT NULL DEFAULT 0,
    peak_viewer_count INT NOT NULL DEFAULT 0,
    like_count BIGINT NOT NULL DEFAULT 0,
    tip_total_amount DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    tip_count INT NOT NULL DEFAULT 0,
    rating_avg DECIMAL(3, 2) NOT NULL DEFAULT 0.00,
    review_count INT NOT NULL DEFAULT 0,
    replay_url VARCHAR(512),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_live_room_tenant_no UNIQUE (tenant_id, room_no)
);

CREATE INDEX IF NOT EXISTS idx_live_room_tenant_status
    ON live_room (tenant_id, status, scheduled_start_at);

CREATE TABLE IF NOT EXISTS live_product (
    id BIGINT PRIMARY KEY,
    tenant_id UUID NOT NULL DEFAULT gen_random_uuid(),
    room_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    sku_id BIGINT,
    product_name VARCHAR(256) NOT NULL,
    sku_name VARCHAR(256),
    image_url VARCHAR(512),
    price DECIMAL(14, 2) NOT NULL,
    original_price DECIMAL(14, 2),
    stock INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'ON_SHELF',
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    click_count BIGINT NOT NULL DEFAULT 0,
    sold_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_live_product_room
    ON live_product (tenant_id, room_id, status, sort_order);

CREATE TABLE IF NOT EXISTS live_gift (
    id BIGINT PRIMARY KEY,
    tenant_id UUID NOT NULL DEFAULT gen_random_uuid(),
    name VARCHAR(64) NOT NULL,
    icon_url VARCHAR(512),
    price DECIMAL(14, 2) NOT NULL,
    currency VARCHAR(8) NOT NULL DEFAULT 'CNY',
    sort_order INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_live_gift_enabled
    ON live_gift (tenant_id, enabled, sort_order);

CREATE TABLE IF NOT EXISTS live_tip (
    id BIGINT PRIMARY KEY,
    tenant_id UUID NOT NULL DEFAULT gen_random_uuid(),
    tip_no VARCHAR(64) NOT NULL,
    room_id BIGINT NOT NULL,
    gift_id BIGINT,
    gift_name VARCHAR(64),
    user_id VARCHAR(64) NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    amount DECIMAL(14, 2) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    payment_no VARCHAR(64),
    payment_channel VARCHAR(32),
    transaction_id VARCHAR(128),
    idempotency_key VARCHAR(64),
    message VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    paid_at TIMESTAMP,
    CONSTRAINT uk_live_tip_tenant_no UNIQUE (tenant_id, tip_no)
);

CREATE INDEX IF NOT EXISTS idx_live_tip_room
    ON live_tip (tenant_id, room_id, status, created_at);

CREATE INDEX IF NOT EXISTS idx_live_tip_user
    ON live_tip (tenant_id, user_id, created_at);

CREATE UNIQUE INDEX IF NOT EXISTS uk_live_tip_idempotency
    ON live_tip (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE IF NOT EXISTS live_review (
    id BIGINT PRIMARY KEY,
    tenant_id UUID NOT NULL DEFAULT gen_random_uuid(),
    room_id BIGINT NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    order_no VARCHAR(64),
    product_id BIGINT,
    rating SMALLINT NOT NULL,
    content TEXT,
    images_json JSONB,
    is_anonymous BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    reject_reason VARCHAR(255),
    reply_content TEXT,
    replied_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_live_review_room
    ON live_review (tenant_id, room_id, status, created_at);

CREATE TABLE IF NOT EXISTS live_message (
    id BIGINT PRIMARY KEY,
    tenant_id UUID NOT NULL DEFAULT gen_random_uuid(),
    room_id BIGINT NOT NULL,
    user_id VARCHAR(64),
    nickname VARCHAR(64),
    content VARCHAR(500) NOT NULL,
    type VARCHAR(16) NOT NULL DEFAULT 'CHAT',
    product_id BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_live_message_room
    ON live_message (tenant_id, room_id, id);
