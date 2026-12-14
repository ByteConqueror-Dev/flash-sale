-- One row per order, so a redelivered message cannot reserve stock twice
CREATE TABLE reservation (
    order_id   BIGINT      PRIMARY KEY,
    product_id BIGINT      NOT NULL,
    quantity   INTEGER     NOT NULL CHECK (quantity > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
