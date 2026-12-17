CREATE TABLE carts (
	id         UUID PRIMARY KEY,
	status     VARCHAR(20) NOT NULL DEFAULT 'OPEN',
	created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cart_items (
	cart_id    UUID         NOT NULL REFERENCES carts (id),
	product_id VARCHAR(100) NOT NULL,
	quantity   INTEGER      NOT NULL CHECK (quantity > 0),
	PRIMARY KEY (cart_id, product_id)
);

CREATE TABLE orders (
	id         UUID PRIMARY KEY,
	cart_id    UUID          NOT NULL REFERENCES carts (id),
	account_id UUID,
	status     VARCHAR(20)   NOT NULL,
	total      NUMERIC(12,2) NOT NULL,
	created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
	-- a cart can be checked out only once
	CONSTRAINT orders_cart_unique UNIQUE (cart_id)
);

CREATE TABLE order_lines (
	order_id   UUID          NOT NULL REFERENCES orders (id),
	product_id VARCHAR(100)  NOT NULL,
	name       VARCHAR(255)  NOT NULL,
	unit_price NUMERIC(12,2) NOT NULL,
	quantity   INTEGER       NOT NULL,
	PRIMARY KEY (order_id, product_id)
);
