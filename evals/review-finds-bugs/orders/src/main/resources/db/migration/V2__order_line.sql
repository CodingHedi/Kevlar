CREATE TABLE order_line (
    order_id BIGINT      NOT NULL REFERENCES orders (id),
    sku      VARCHAR(40) NOT NULL,
    quantity INT         NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, sku)
);
