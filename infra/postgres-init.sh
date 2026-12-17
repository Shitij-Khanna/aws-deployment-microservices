#!/bin/sh
# Runs once, when the Postgres data directory is empty. One server, one database and one login per service
# (the same shape as a single RDS instance with a database per service).
set -e

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" <<SQL
CREATE ROLE account  LOGIN PASSWORD '${ACCOUNT_DB_PASSWORD}';
CREATE DATABASE account  OWNER account;
CREATE ROLE checkout LOGIN PASSWORD '${CHECKOUT_DB_PASSWORD}';
CREATE DATABASE checkout OWNER checkout;
SQL
