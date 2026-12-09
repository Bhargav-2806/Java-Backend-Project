-- Running total consumed per wallet per business day (Asia/Kolkata — see docs/01-project-plan.md
-- confirmed decisions). No FK to wallet_limit on purpose: usage is checked against whatever the
-- limit happens to be right now, not frozen at the row's creation time.
CREATE TABLE daily_limit_usage (
    wallet_id    UUID          NOT NULL REFERENCES wallet (id),
    usage_date   DATE          NOT NULL,
    used_amount  NUMERIC(19,2) NOT NULL DEFAULT 0.00,
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT pk_daily_limit_usage PRIMARY KEY (wallet_id, usage_date),
    CONSTRAINT chk_daily_limit_usage_non_negative CHECK (used_amount >= 0)
);
