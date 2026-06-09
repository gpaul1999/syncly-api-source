-- Enable UUID generation
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ============================================================
-- USERS
-- ============================================================
CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    plan          VARCHAR(50)  NOT NULL DEFAULT 'free',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at    TIMESTAMPTZ
);

CREATE INDEX idx_users_email ON users(email) WHERE deleted_at IS NULL;

-- ============================================================
-- SHOPS  (1 user → many shops, across platforms)
-- ============================================================
CREATE TABLE shops (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID         NOT NULL REFERENCES users(id),
    platform         VARCHAR(50)  NOT NULL,               -- SHOPEE | TIKTOK
    platform_shop_id VARCHAR(255) NOT NULL,
    shop_name        VARCHAR(255),
    access_token     TEXT,                                -- AES-256 encrypted
    refresh_token    TEXT,                                -- AES-256 encrypted
    shop_cipher      TEXT,                                -- TikTok only
    token_expires_at TIMESTAMPTZ,
    status           VARCHAR(50)  NOT NULL DEFAULT 'ACTIVE', -- ACTIVE | EXPIRED | REVOKED
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at       TIMESTAMPTZ,
    UNIQUE (user_id, platform, platform_shop_id)
);

CREATE INDEX idx_shops_user_id        ON shops(user_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_shops_status         ON shops(status)  WHERE deleted_at IS NULL;
CREATE INDEX idx_shops_token_expires  ON shops(token_expires_at) WHERE status = 'ACTIVE';

-- ============================================================
-- PRODUCTS  (Syncly-internal product catalog)
-- ============================================================
CREATE TABLE products (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID         NOT NULL REFERENCES users(id),
    name         VARCHAR(255) NOT NULL,
    internal_sku VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at   TIMESTAMPTZ
);

CREATE INDEX idx_products_user_id ON products(user_id) WHERE deleted_at IS NULL;

-- ============================================================
-- PRODUCT MAPPINGS  (Syncly SKU ↔ platform SKU)
-- ============================================================
CREATE TABLE product_mappings (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id       UUID         NOT NULL REFERENCES products(id),
    shop_id          UUID         NOT NULL REFERENCES shops(id),
    platform_item_id VARCHAR(255) NOT NULL,
    platform_sku     VARCHAR(255),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (product_id, shop_id)
);

CREATE INDEX idx_product_mappings_product_id ON product_mappings(product_id);
CREATE INDEX idx_product_mappings_shop_id    ON product_mappings(shop_id);

-- ============================================================
-- INVENTORY  (centralised stock per product)
-- ============================================================
CREATE TABLE inventory (
    id                  UUID    PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id          UUID    NOT NULL REFERENCES products(id) UNIQUE,
    quantity            INTEGER NOT NULL DEFAULT 0,
    reserved_quantity   INTEGER NOT NULL DEFAULT 0,     -- locked for pending orders
    low_stock_threshold INTEGER NOT NULL DEFAULT 5,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ============================================================
-- INVENTORY LOGS
-- ============================================================
CREATE TABLE inventory_logs (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    product_id UUID        NOT NULL REFERENCES products(id),
    change     INTEGER     NOT NULL,                    -- positive = restock, negative = sold
    reason     VARCHAR(100) NOT NULL,                   -- ORDER_CREATED | ORDER_CANCELLED | MANUAL
    order_id   UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inventory_logs_product_id ON inventory_logs(product_id);
CREATE INDEX idx_inventory_logs_created_at ON inventory_logs(created_at DESC);

-- ============================================================
-- ORDERS
-- ============================================================
CREATE TABLE orders (
    id                  UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id             UUID           NOT NULL REFERENCES shops(id),
    platform_order_id   VARCHAR(255)   NOT NULL,
    status              VARCHAR(50)    NOT NULL,        -- PENDING | CONFIRMED | SHIPPING | DELIVERED | CANCELLED | RETURNING
    total_amount        NUMERIC(15, 2) NOT NULL DEFAULT 0,
    currency            VARCHAR(10)    NOT NULL DEFAULT 'VND',
    buyer_name          VARCHAR(255),
    buyer_phone         VARCHAR(50),
    shipping_address    TEXT,
    payment_method      VARCHAR(100),
    note                TEXT,
    platform_created_at TIMESTAMPTZ,
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    UNIQUE (shop_id, platform_order_id)
);

CREATE INDEX idx_orders_shop_id          ON orders(shop_id);
CREATE INDEX idx_orders_status           ON orders(status);
CREATE INDEX idx_orders_created_at       ON orders(created_at DESC);
CREATE INDEX idx_orders_platform_order   ON orders(platform_order_id);
CREATE INDEX idx_orders_shop_status      ON orders(shop_id, status);

-- ============================================================
-- ORDER STATUS HISTORY
-- ============================================================
CREATE TABLE order_status_history (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id    UUID        NOT NULL REFERENCES orders(id),
    from_status VARCHAR(50),
    to_status   VARCHAR(50) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_order_status_history_order_id ON order_status_history(order_id);

-- ============================================================
-- ORDER ITEMS
-- ============================================================
CREATE TABLE order_items (
    id           UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id     UUID           NOT NULL REFERENCES orders(id),
    platform_sku VARCHAR(255),
    product_name VARCHAR(255)   NOT NULL,
    quantity     INTEGER        NOT NULL,
    unit_price   NUMERIC(15, 2) NOT NULL,
    total_price  NUMERIC(15, 2) NOT NULL
);

CREATE INDEX idx_order_items_order_id ON order_items(order_id);

-- ============================================================
-- SHIPMENTS
-- ============================================================
CREATE TABLE shipments (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id        UUID        NOT NULL REFERENCES orders(id),
    tracking_number VARCHAR(255),
    carrier         VARCHAR(100),
    status          VARCHAR(50),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shipments_order_id ON shipments(order_id);

-- ============================================================
-- WEBHOOK EVENTS  (idempotency log)
-- ============================================================
CREATE TABLE webhook_events (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    platform     VARCHAR(50)  NOT NULL,
    event_type   VARCHAR(100) NOT NULL,
    event_id     VARCHAR(255),                          -- platform-supplied dedup key
    shop_id      VARCHAR(255),
    payload      JSONB,
    status       VARCHAR(50)  NOT NULL DEFAULT 'PENDING', -- PENDING | PROCESSED | FAILED
    retry_count  INTEGER      NOT NULL DEFAULT 0,
    processed_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    UNIQUE (platform, event_id)
);

CREATE INDEX idx_webhook_events_status     ON webhook_events(status);
CREATE INDEX idx_webhook_events_created_at ON webhook_events(created_at DESC);
