-- =============================================================================
--  CodeAlpha Stock Trading Platform  --  PostgreSQL Schema
--  Run this ONCE against your database before starting with storage.mode=postgres
--
--  psql -U <user> -d <database> -f backend/db/schema.sql
-- =============================================================================

-- Users ------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS users (
    username       VARCHAR(64)    PRIMARY KEY,
    full_name      VARCHAR(128)   NOT NULL,
    password_hash  VARCHAR(256)   NOT NULL,
    salt           VARCHAR(128)   NOT NULL,
    cash_balance   NUMERIC(18,2)  NOT NULL DEFAULT 100000.00,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

-- Stocks (seeded once at startup) ----------------------------------------
CREATE TABLE IF NOT EXISTS stocks (
    symbol        VARCHAR(16)    PRIMARY KEY,
    company_name  VARCHAR(128)   NOT NULL,
    open_price    NUMERIC(18,2)  NOT NULL,
    current_price NUMERIC(18,2)  NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

-- Holdings (one row per user+symbol position) ----------------------------
CREATE TABLE IF NOT EXISTS holdings (
    username      VARCHAR(64)    NOT NULL REFERENCES users(username) ON DELETE CASCADE,
    symbol        VARCHAR(16)    NOT NULL REFERENCES stocks(symbol),
    quantity      INTEGER        NOT NULL CHECK (quantity >= 0),
    avg_buy_price NUMERIC(18,2)  NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    PRIMARY KEY (username, symbol)
);

-- Transactions (immutable trade log) -------------------------------------
CREATE TABLE IF NOT EXISTS transactions (
    id             VARCHAR(64)    PRIMARY KEY,
    username       VARCHAR(64)    NOT NULL REFERENCES users(username) ON DELETE CASCADE,
    symbol         VARCHAR(16)    NOT NULL,
    type           VARCHAR(8)     NOT NULL CHECK (type IN ('BUY','SELL')),
    quantity       INTEGER        NOT NULL CHECK (quantity > 0),
    price_per_unit NUMERIC(18,2)  NOT NULL,
    total_amount   NUMERIC(18,2)  GENERATED ALWAYS AS (quantity * price_per_unit) STORED,
    executed_at    TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_transactions_username ON transactions(username);
CREATE INDEX IF NOT EXISTS idx_transactions_executed ON transactions(executed_at DESC);

-- Portfolio snapshots (performance over time) ----------------------------
CREATE TABLE IF NOT EXISTS portfolio_snapshots (
    id              BIGSERIAL      PRIMARY KEY,
    username        VARCHAR(64)    NOT NULL REFERENCES users(username) ON DELETE CASCADE,
    snapshot_time   TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    cash_balance    NUMERIC(18,2)  NOT NULL,
    holdings_value  NUMERIC(18,2)  NOT NULL,
    total_value     NUMERIC(18,2)  GENERATED ALWAYS AS (cash_balance + holdings_value) STORED
);
CREATE INDEX IF NOT EXISTS idx_snapshots_username ON portfolio_snapshots(username);
CREATE INDEX IF NOT EXISTS idx_snapshots_time     ON portfolio_snapshots(snapshot_time ASC);
