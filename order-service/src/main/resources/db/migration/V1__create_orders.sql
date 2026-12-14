CREATE TABLE orders (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    idempotency_key VARCHAR(100)   NOT NULL UNIQUE,
    product_id      BIGINT         NOT NULL,
    quantity        INTEGER        NOT NULL CHECK (quantity > 0),
    total_amount    NUMERIC(12, 2) NOT NULL CHECK (total_amount > 0),
    status          VARCHAR(20)    NOT NULL CHECK (status IN ('PENDING', 'RESERVED', 'REJECTED', 'FAILED')),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now()
);
