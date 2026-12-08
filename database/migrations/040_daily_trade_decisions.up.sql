-- ==========================================
-- 40. CREATE DAILY TRADE DECISIONS TABLE & SEQUENCE
-- ==========================================

CREATE TABLE IF NOT EXISTS public.daily_trade_decisions (
    daily_trade_decision_id INT8 NOT NULL PRIMARY KEY,
    ticker_id INT8 NOT NULL,
    price_date DATE NOT NULL,
    decision VARCHAR(16) NOT NULL,
    conviction VARCHAR(16),
    rule_details JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_daily_trade_decisions_ticker
        FOREIGN KEY (ticker_id) REFERENCES public.tickers(ticker_id) ON DELETE CASCADE,
    CONSTRAINT uk_daily_trade_decisions_ticker_date
        UNIQUE (ticker_id, price_date)
);

CREATE SEQUENCE IF NOT EXISTS public.daily_trade_decisions_seq
    START WITH 1 INCREMENT BY 50 OWNED BY public.daily_trade_decisions.daily_trade_decision_id;

ALTER TABLE public.daily_trade_decisions
    ALTER COLUMN daily_trade_decision_id SET DEFAULT nextval('public.daily_trade_decisions_seq');
