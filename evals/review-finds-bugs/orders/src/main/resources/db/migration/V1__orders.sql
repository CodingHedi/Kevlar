CREATE TABLE orders (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    customer_id BIGINT         NOT NULL,
    total       NUMERIC(12, 2) NOT NULL CHECK (total >= 0),
    status      VARCHAR(20)    NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL
);
CREATE INDEX orders_customer_id ON orders (customer_id);
