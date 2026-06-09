-- V1 created a minimal shipments table; drop it and recreate with full schema
DROP TABLE IF EXISTS shipments CASCADE;

CREATE TABLE shipments (
    id                  UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id            UUID         NOT NULL REFERENCES orders(id),
    shop_id             UUID         NOT NULL REFERENCES shops(id),
    carrier             VARCHAR(50)  NOT NULL,
    status              VARCHAR(50)  NOT NULL DEFAULT 'CREATED',
    tracking_code       VARCHAR(255),
    label_url           TEXT,
    fee                 NUMERIC(15,2),
    estimated_delivery  TIMESTAMPTZ,
    note                TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at          TIMESTAMPTZ
);

CREATE INDEX idx_shipments_order_id  ON shipments(order_id)  WHERE deleted_at IS NULL;
CREATE INDEX idx_shipments_shop_id   ON shipments(shop_id)   WHERE deleted_at IS NULL;
CREATE INDEX idx_shipments_tracking  ON shipments(carrier, tracking_code) WHERE deleted_at IS NULL;

CREATE TABLE shipment_status_history (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    shipment_id  UUID         NOT NULL REFERENCES shipments(id),
    from_status  VARCHAR(50),
    to_status    VARCHAR(50)  NOT NULL,
    description  TEXT,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_shipment_history_shipment_id ON shipment_status_history(shipment_id);
