CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Orders placed before login existed belong to no one (user 0)
ALTER TABLE orders ADD COLUMN user_id BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders ALTER COLUMN user_id DROP DEFAULT;

-- An idempotency key is private to the user who sent it
ALTER TABLE orders DROP CONSTRAINT orders_idempotency_key_key;
ALTER TABLE orders ADD CONSTRAINT orders_user_idempotency_key UNIQUE (user_id, idempotency_key);
