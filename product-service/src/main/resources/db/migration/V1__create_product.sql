CREATE TABLE product (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           VARCHAR(150)   NOT NULL,
    description    VARCHAR(1000),
    price          NUMERIC(12, 2) NOT NULL CHECK (price > 0),
    sale_starts_at TIMESTAMPTZ    NOT NULL,
    sale_ends_at   TIMESTAMPTZ    NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CHECK (sale_ends_at > sale_starts_at)
);
