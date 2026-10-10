-- Hibernate created MySQL ENUM columns; plain VARCHAR lets new enum values ship without ALTERs.
ALTER TABLE users MODIFY role VARCHAR(20) NOT NULL;
ALTER TABLE products MODIFY type VARCHAR(20) NOT NULL;
ALTER TABLE orders MODIFY status VARCHAR(20) NOT NULL;

-- Usernames and emails were only unique by convention in application code.
ALTER TABLE users ADD CONSTRAINT uk_users_user_name UNIQUE (user_name);
ALTER TABLE users ADD CONSTRAINT uk_users_email UNIQUE (email);

-- One line per product per cart, even under double-submits.
ALTER TABLE cart_items ADD CONSTRAINT uk_cart_items_cart_product UNIQUE (cart_id, product_id);

-- Optimistic locking for concurrent product edits, and soft delete so products
-- referenced by past orders can be retired without breaking order history.
ALTER TABLE products ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE products ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
