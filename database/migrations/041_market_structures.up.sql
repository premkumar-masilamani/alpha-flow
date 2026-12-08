-- ==========================================
-- 41. CREATE DAILY AND WEEKLY MARKET STRUCTURES TABLES & SEQUENCES
-- ==========================================

CREATE TABLE IF NOT EXISTS public.daily_market_structures (
    daily_market_structure_id INT8 NOT NULL PRIMARY KEY,
    ticker_id INT8 NOT NULL,
    price_date DATE NOT NULL,
    trend VARCHAR(16) NOT NULL,
    swing_type VARCHAR(8),
    swing_price NUMERIC(18, 4),
    atr_at_swing NUMERIC(18, 4),
    swing_confirmed_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_daily_market_structures_ticker
        FOREIGN KEY (ticker_id) REFERENCES public.tickers(ticker_id) ON DELETE CASCADE,
    CONSTRAINT uk_daily_market_structures_ticker_date
        UNIQUE (ticker_id, price_date),
    CONSTRAINT chk_daily_market_structures_trend
        CHECK (trend IN ('UPTREND', 'DOWNTREND', 'SIDEWAYS')),
    CONSTRAINT chk_daily_market_structures_swing_type
        CHECK (swing_type IS NULL OR swing_type IN ('HIGH', 'LOW')),
    CONSTRAINT chk_daily_market_structures_swing_all_or_none
        CHECK (
            (swing_type IS NULL AND swing_price IS NULL AND atr_at_swing IS NULL AND swing_confirmed_date IS NULL)
            OR
            (swing_type IS NOT NULL AND swing_price IS NOT NULL AND atr_at_swing IS NOT NULL AND swing_confirmed_date IS NOT NULL)
        )
);

CREATE SEQUENCE IF NOT EXISTS public.daily_market_structures_seq
    START WITH 1 INCREMENT BY 50 OWNED BY public.daily_market_structures.daily_market_structure_id;

ALTER TABLE public.daily_market_structures
    ALTER COLUMN daily_market_structure_id SET DEFAULT nextval('public.daily_market_structures_seq');

CREATE INDEX IF NOT EXISTS idx_daily_market_structures_swings
    ON public.daily_market_structures (ticker_id, price_date ASC)
    WHERE swing_type IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.weekly_market_structures (
    weekly_market_structure_id INT8 NOT NULL PRIMARY KEY,
    ticker_id INT8 NOT NULL,
    price_date DATE NOT NULL,
    trend VARCHAR(16) NOT NULL,
    swing_type VARCHAR(8),
    swing_price NUMERIC(18, 4),
    atr_at_swing NUMERIC(18, 4),
    swing_confirmed_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_weekly_market_structures_ticker
        FOREIGN KEY (ticker_id) REFERENCES public.tickers(ticker_id) ON DELETE CASCADE,
    CONSTRAINT uk_weekly_market_structures_ticker_date
        UNIQUE (ticker_id, price_date),
    CONSTRAINT chk_weekly_market_structures_trend
        CHECK (trend IN ('UPTREND', 'DOWNTREND', 'SIDEWAYS')),
    CONSTRAINT chk_weekly_market_structures_swing_type
        CHECK (swing_type IS NULL OR swing_type IN ('HIGH', 'LOW')),
    CONSTRAINT chk_weekly_market_structures_swing_all_or_none
        CHECK (
            (swing_type IS NULL AND swing_price IS NULL AND atr_at_swing IS NULL AND swing_confirmed_date IS NULL)
            OR
            (swing_type IS NOT NULL AND swing_price IS NOT NULL AND atr_at_swing IS NOT NULL AND swing_confirmed_date IS NOT NULL)
        )
);

CREATE SEQUENCE IF NOT EXISTS public.weekly_market_structures_seq
    START WITH 1 INCREMENT BY 50 OWNED BY public.weekly_market_structures.weekly_market_structure_id;

ALTER TABLE public.weekly_market_structures
    ALTER COLUMN weekly_market_structure_id SET DEFAULT nextval('public.weekly_market_structures_seq');

CREATE INDEX IF NOT EXISTS idx_weekly_market_structures_swings
    ON public.weekly_market_structures (ticker_id, price_date ASC)
    WHERE swing_type IS NOT NULL;
