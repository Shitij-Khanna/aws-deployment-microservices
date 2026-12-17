CREATE TABLE accounts (
	id            UUID PRIMARY KEY,
	email         VARCHAR(255) NOT NULL,
	name          VARCHAR(255) NOT NULL,
	password_hash VARCHAR(100) NOT NULL,
	created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
	CONSTRAINT accounts_email_unique UNIQUE (email)
);
