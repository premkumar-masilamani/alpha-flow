-- ==========================================
-- 41. DROP DAILY AND WEEKLY MARKET STRUCTURES TABLES & SEQUENCES
-- ==========================================

DROP TABLE IF EXISTS public.weekly_market_structures CASCADE;
DROP SEQUENCE IF EXISTS public.weekly_market_structures_seq CASCADE;

DROP TABLE IF EXISTS public.daily_market_structures CASCADE;
DROP SEQUENCE IF EXISTS public.daily_market_structures_seq CASCADE;
