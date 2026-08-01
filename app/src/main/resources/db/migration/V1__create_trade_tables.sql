-- V1: core tables for the treasury trade system.

-- Main table: one row per trade (T-Bill or Repo).
CREATE TABLE trade (
    id               NUMBER GENERATED ALWAYS AS IDENTITY PRIMARY KEY, -- auto-increment surrogate key
    trade_ref        VARCHAR2(30)   NOT NULL,   -- business reference, e.g. TB-20261121-0001
    trade_type       VARCHAR2(20)   NOT NULL,   -- T_BILL or REPO
    counterparty     VARCHAR2(100)  NOT NULL,   -- who we trade with
    currency         VARCHAR2(3)    NOT NULL,   -- ISO currency code, e.g. CAD
    notional         NUMBER(18,2)   NOT NULL,   -- face amount of the deal
    rate_pct         NUMBER(9,6)    NOT NULL,   -- annual rate in percent, e.g. 2.750000
    trade_date       DATE           NOT NULL,   -- date the deal was agreed
    settlement_date  DATE           NOT NULL,   -- date cash/securities exchange
    maturity_date    DATE           NOT NULL,   -- date the deal ends
    status           VARCHAR2(20)   NOT NULL,   -- NEW, VALIDATED, CONFIRMED, SETTLED, CANCELLED
    version          NUMBER(10)     DEFAULT 0 NOT NULL, -- optimistic locking counter (used by JPA)
    created_at       TIMESTAMP      DEFAULT SYSTIMESTAMP NOT NULL,
    updated_at       TIMESTAMP      DEFAULT SYSTIMESTAMP NOT NULL,
    CONSTRAINT uq_trade_ref UNIQUE (trade_ref),
    CONSTRAINT ck_trade_type   CHECK (trade_type IN ('T_BILL', 'REPO')),
    CONSTRAINT ck_trade_status CHECK (status IN ('NEW','VALIDATED','CONFIRMED','SETTLED','CANCELLED')),
    CONSTRAINT ck_trade_notional CHECK (notional > 0),
    CONSTRAINT ck_trade_dates CHECK (settlement_date >= trade_date AND maturity_date > settlement_date)
);

-- Audit trail: every status change is recorded here and never updated or deleted.
CREATE TABLE trade_audit (
    id            NUMBER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    trade_id      NUMBER         NOT NULL,
    old_status    VARCHAR2(20),               -- NULL for the first record (creation)
    new_status    VARCHAR2(20)   NOT NULL,
    changed_by    VARCHAR2(50)   NOT NULL,    -- user name performing the action
    changed_at    TIMESTAMP      DEFAULT SYSTIMESTAMP NOT NULL,
    comment_text  VARCHAR2(400),
    CONSTRAINT fk_audit_trade FOREIGN KEY (trade_id) REFERENCES trade(id)
);

-- Index to speed up "show history of trade X" and "list trades by status" queries.
CREATE INDEX idx_audit_trade_id ON trade_audit(trade_id);
CREATE INDEX idx_trade_status   ON trade(status);
