-- Orders placed before payments existed are treated as paid.
ALTER TABLE orders ADD COLUMN payment_status VARCHAR(20) NOT NULL DEFAULT 'PAID';
ALTER TABLE orders ALTER COLUMN payment_status DROP DEFAULT;

-- Client-supplied key that makes checkout safe to retry; NULL for legacy orders.
ALTER TABLE orders ADD COLUMN idempotency_key VARCHAR(64) NULL;
ALTER TABLE orders ADD CONSTRAINT uk_orders_customer_idempotency UNIQUE (customer_id, idempotency_key);

CREATE TABLE payments (
    id                 BIGINT         NOT NULL AUTO_INCREMENT,
    order_id           BIGINT         NOT NULL,
    amount             DECIMAL(38, 2) NOT NULL,
    currency           VARCHAR(3)     NOT NULL,
    status             VARCHAR(20)    NOT NULL,
    provider           VARCHAR(30)    NOT NULL,
    provider_reference VARCHAR(100)   NULL,
    idempotency_key    VARCHAR(64)    NOT NULL,
    card_last4         VARCHAR(4)     NULL,
    failure_reason     VARCHAR(255)   NULL,
    created_at         DATETIME(6)    NOT NULL,
    updated_at         DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_payments_order UNIQUE (order_id),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES orders (id)
);
