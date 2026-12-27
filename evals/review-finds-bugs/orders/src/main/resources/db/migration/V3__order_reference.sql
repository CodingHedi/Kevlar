ALTER TABLE orders ADD COLUMN reference VARCHAR(40) NOT NULL;
CREATE UNIQUE INDEX orders_reference ON orders (customer_id, reference);
