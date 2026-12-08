# Data Ingestion & Weekly Price Aggregation

## 1. Purpose & Role in Pipeline

This stage forms the data foundation of AlphaFlow across two pipeline steps:

1. **Step 1 (`DOWNLOAD_DAILY_PRICE` — `YahooFinanceDownloader`):** Fetches end-of-day OHLCV bars from the Yahoo Finance Chart API for every active, non-stale ticker whose stored history lags behind its market's latest expected trading date. Includes a 7-bar overlap corporate-action drift detector (`is_stale` gating) and a 1-second inter-request rate limiter.
2. **Step 6 (`CALCULATE_WEEKLY_PRICE` — `WeeklyPriceCalculator`):** Rolls up persisted `daily_prices` into Monday-keyed `weekly_prices` candles, incrementally refreshing the in-progress trading week as new daily closes arrive.

### Upstream & Downstream Dependencies
- **Upstream:** Active ticker metadata in `tickers` (`is_active = true`).
- **Downstream (from `daily_prices`):** Steps 2–5 (Daily S&R, Candlestick Patterns, Indicators, Chart Patterns), Step 6 (`WeeklyPriceCalculator`), Step 11 (`TradeDecisionCalculator` via `DailyCandleSnapshot`), and REST endpoints `GET /api/tickers/{symbol}/prices?timeframe=daily`, `GET /api/tickers/{symbol}/indicators`, and `GET /api/tickers/{symbol}/candlestick-patterns`.
- **Downstream (from `weekly_prices`):** Steps 7–10 (Weekly S&R, Candlestick Patterns, Indicators, Chart Patterns) and REST endpoints with `?timeframe=weekly`.

---

## 2. Code Grounding & DB Entities

### Source Classes
| Component | Fully Qualified Class | Key Methods |
| :--- | :--- | :--- |
| Daily Downloader | `com.alphaflow.engine.downloaders.YahooFinanceDownloader` | `shouldRun`, `execute`, `downloadAndPersistForTicker`, `hasPriceDrift`, `throttle` |
| HTTP Client | `com.alphaflow.engine.downloaders.yahoofinance.YahooFinanceClient` | `fetchDailyPrices(Ticker, long, long)` |
| JSON Parser | `com.alphaflow.engine.downloaders.yahoofinance.YahooResponseParser` | `parse(String, Ticker)` |
| Weekly Aggregator | `com.alphaflow.engine.calculators.WeeklyPriceCalculator` | `shouldRun`, `execute`, `processTicker`, `computeWeeklyBars`, `saveWeeklyBars` |
| Market Gating | `com.alphaflow.engine.calculators.PipelineGating` | `getLatestExpectedTradingDate`, `requiresWeeklyPriceUpdate`, `isInProgressTradingWeek` |
| Stale Reset Controller & Service | `TickerResetController` / `TickerDataResetService` | `DELETE /api/tickers/{symbol}/data` → `resetTickerData(String symbol)` (purges `daily_trade_decisions` + all analytics & prices) |

### Configuration Constants
- **`com.alphaflow.engine.configs.YahooFinanceConfig`:**
  - `DOWNLOAD_URL = "https://query1.finance.yahoo.com/v8/finance/chart/{symbol}?period1={start}&period2={end}&interval=1d"`
  - `DELAY_MILLISECONDS = 1000L`
  - `BACKFILL_START_DATE = LocalDate.of(1900, 1, 1)`
  - `OVERLAP_BARS = 7`
  - `PRICE_SCALE = 4`
  - `DRIFT_THRESHOLD = 0.005` (0.5%)
  - `DRIFT_MATH_CONTEXT = MathContext(12, RoundingMode.HALF_UP)`
- **`com.alphaflow.engine.configs.MarketConfig` & `com.alphaflow.persistence.enums.Country`:**
  - `Country.US`: `America/New_York`, close `16:00` (`US_MARKET_CLOSE_TIME`)
  - `Country.IN`: `Asia/Kolkata`, close `15:30` (`IN_MARKET_CLOSE_TIME`)

### Database Entities & Tables
| Entity | Table | Primary Key | Unique Constraint / Key Indexes |
| :--- | :--- | :--- | :--- |
| `Ticker` | `tickers` | `ticker_id` (`IDENTITY`) | `uk_tickers (ticker_symbol)`, `idx_tickers_symbol_lower`, `is_active`, `is_stale` |
| `DailyPrice` | `daily_prices` | `daily_price_id` (`SEQUENCE`, `daily_prices_seq` inc 50) | `uk_daily_prices (ticker_id, price_date)`, `idx_daily_prices_lookup (ticker_id, price_date DESC)` |
| `WeeklyPrice` | `weekly_prices` | `weekly_price_id` (`SEQUENCE`, `weekly_prices_seq` inc 50) | `uk_weekly_prices (ticker_id, price_date)`, `idx_weekly_prices_lookup (ticker_id, price_date DESC)` |

All OHLCV columns (`price_open`, `price_high`, `price_low`, `price_close`, `volume`) are stored as `NUMERIC(18, 4) NOT NULL` (`BigDecimal`).

---

## 3. Mathematical / Algorithmic Logic

### 3.1 Expected Trading Date (`PipelineGating.getLatestExpectedTradingDate`)
Given a market `Country` with timezone $Z$ and close time $T_{\text{close}}$ (`16:00` ET for US, `15:30` IST for IN), at current instant $t$:

$$
d_{\text{cand}} = \begin{cases}
d_{\text{local}}(t, Z) & \text{if } \text{time}_{\text{local}}(t, Z) \ge T_{\text{close}} \\
d_{\text{local}}(t, Z) - 1\text{ day} & \text{otherwise}
\end{cases}
$$

Weekend rollback then maps Saturday to Friday ($-1$ day) and Sunday to Friday ($-2$ days):

$$
d_{\text{expected}} = \begin{cases}
d_{\text{cand}} - 1 & \text{if } \text{dow}(d_{\text{cand}}) = \text{SATURDAY} \\
d_{\text{cand}} - 2 & \text{if } \text{dow}(d_{\text{cand}}) = \text{SUNDAY} \\
d_{\text{cand}} & \text{otherwise}
\end{cases}
$$

### 3.2 Rate Limiting & Overlap Fetch Window
- **Throttle:** Uses an `AtomicLong nextAllowedTimeMs` scheduling slot with `DELAY_MILLISECONDS = 1000L`:
  $$t_{\text{sched}} = \max(t_{\text{prev}}, t_{\text{now}}) + 1000\text{ ms}, \quad \text{sleep} = \max(0,\; t_{\text{sched}} - 1000 - t_{\text{now}})$$
- **Overlap Window:** Loads the latest `OVERLAP_BARS = 7` stored `DailyPrice` rows (`findLatestByTickerAndEndDate(..., PageRequest.of(0, 7))`).
  - Fresh ticker (no stored bars): `startDate = 1900-01-02` (`BACKFILL_START_DATE + 1`).
  - Existing ticker: `startDate = recentStoredBars.getLast().getPriceDate()` (oldest of the 7 overlap bars).
  - `startTs = startDate.atStartOfDay(UTC).toEpochSecond()`.
  - `endTs = max(Instant.now().epochSecond, expectedTradingDate.plusDays(1).atStartOfDay(UTC).toEpochSecond())`.

### 3.3 Corporate Action / Price Drift Detection (`hasPriceDrift`)
To protect historical indicators and patterns from silent retroactive stock-split or dividend adjustments, every fetched bar whose date matches one of the 7 overlap bars with $C_{\text{stored}} > 0$ is checked at scale 4 (`RoundingMode.HALF_UP`):

$$
\delta = \frac{\left|\,\text{round}_4(C_{\text{fetched}}) - C_{\text{stored}}\,\right|}{C_{\text{stored}}} \quad (\text{precision } 12, \text{ HALF\_UP})
$$

If $\delta > 0.005$ (`DRIFT_THRESHOLD = 0.5%`), the ticker is marked `is_stale = true`, persisted via `tickerRepository.save(ticker)`, and **no new bars are saved**. Stale tickers are excluded from `hasPendingDailyPrices` and `findLatestPriceDatesForActiveTickers` until reset via `DELETE /api/tickers/{symbol}/data`.

### 3.4 Response Parsing & Idempotent Persistence
`YahooResponseParser.parse(...)` iterates up to `min(timestamp, open, high, low, close, volume)` array lengths:
- Drops any bar with a `null` OHLCV field.
- Drops any bar where `open <= 0`, `high <= 0`, `low <= 0`, or `close <= 0` (`volume == 0` is permitted).
- Converts epoch seconds to `LocalDate` in `ZoneOffset.UTC` and deduplicates by date in a `LinkedHashMap` (last entry wins).
- `YahooFinanceDownloader` filters fetched bars to `priceDate > actualLatestDate` before calling `dailyPriceRepository.saveAll(...)`, guaranteeing idempotency against `uk_daily_prices (ticker_id, price_date)`.

### 3.5 Weekly Candle Rollup (`WeeklyPriceCalculator`)
Daily bars from `latestCalculatedDate` onward (or full history on cold start) are grouped by **ISO Monday anchor**:

$$
w(d) = d.\text{with}(\text{TemporalAdjusters.previousOrSame}(\text{DayOfWeek.MONDAY}))
$$

For each Monday-keyed group $G_w = [b_1, b_2, \dots, b_m]$ sorted ascending by `priceDate`:

$$
\begin{aligned}
\text{Open}_w &= b_1.\text{open}, & \text{Close}_w &= b_m.\text{close} \\
\text{High}_w &= \max_{1 \le k \le m} b_k.\text{high}, & \text{Low}_w &= \min_{1 \le k \le m} b_k.\text{low} \\
\text{Volume}_w &= \sum_{k=1}^{m} b_k.\text{volume}
\end{aligned}
$$

Existing `WeeklyPrice` rows from `startDate` onward are bulk-loaded into a `Map<LocalDate, WeeklyPrice>`; matching Monday keys are updated in-place (refreshing the in-progress trading week) and new Monday keys are inserted via `weeklyPriceRepository.saveAll(...)`.

---

## 4. Code-Derived Mermaid Flowchart

### 4.1 Daily Price Ingestion (`YahooFinanceDownloader`)

```mermaid
flowchart TD
    Start["Step 1: DOWNLOAD_DAILY_PRICE"] --> Gate{"hasPendingDailyPrices(usExpected, inExpected)?"}
    Gate -- No --> Skip["Skip step (all active non-stale tickers up to date)"]
    Gate -- Yes --> LoadMap["Load latestSavedDates for isActive=true AND isStale=false"]
    LoadMap --> Loop["For each ticker in latestSavedDates"]
    Loop --> Exp["Compute expectedTradingDate(ticker.country, now)"]
    Exp --> Behind{"latestSavedDate == null OR latestSavedDate < expectedTradingDate?"}
    Behind -- No --> NextTicker{"More tickers?"}
    Behind -- Yes --> Throttle["throttle(): enforce 1000ms spacing"]
    Throttle --> Overlap["Fetch up to 7 stored overlap bars (DESC)"]
    Overlap --> Window["Compute startTs (oldest overlap bar or 1900-01-02) and endTs"]
    Window --> Fetch["YahooFinanceClient.fetchDailyPrices(ticker, startTs, endTs)"]
    Fetch --> Parse["YahooResponseParser.parse(): filter nulls, OHLC <= 0, dedupe by UTC date"]
    Parse --> Empty{"Parsed list empty?"}
    Empty -- Yes --> NextTicker
    Empty -- No --> Drift{"hasPriceDrift(): any overlap bar |round4(fetched) - stored| / stored > 0.005?"}
    Drift -- Yes --> MarkStale["Set ticker.isStale = true, save ticker, skip saving bars"]
    MarkStale --> NextTicker
    Drift -- No --> FilterNew["Filter bars where priceDate > actualLatestDate"]
    FilterNew --> HasNew{"newDailyPriceData non-empty?"}
    HasNew -- Yes --> Save["dailyPriceRepository.saveAll(newDailyPriceData)"]
    HasNew -- No --> NextTicker
    Save --> NextTicker
    NextTicker -- Yes --> Loop
    NextTicker -- No --> End["Step 1 Complete"]
```

### 4.2 Weekly Candle Aggregation (`WeeklyPriceCalculator`)

```mermaid
flowchart TD
    WStart["Step 6: CALCULATE_WEEKLY_PRICE"] --> WGate{"weeklyPriceRepository.hasPendingWeeklyPrices()?"}
    WGate -- No --> WSkip["Skip step"]
    WGate -- Yes --> LoadActive["Load active tickers and latest weekly priceDate map"]
    LoadActive --> WLoop["For each active ticker (REQUIRES_NEW via self-proxy)"]
    WLoop --> HasLast{"latestCalculatedDate != null?"}
    HasLast -- Yes --> LoadInc["Load daily_prices where priceDate >= latestCalculatedDate ASC"]
    HasLast -- No --> LoadAll["Load all daily_prices for ticker ASC"]
    LoadInc --> AnyDaily{"dailyBars empty?"}
    LoadAll --> AnyDaily
    AnyDaily -- Yes --> WNext{"More tickers?"}
    AnyDaily -- No --> Group["Group dailyBars by previousOrSame(MONDAY) anchor"]
    Group --> Agg["For each week: Open=first, Close=last, High=max, Low=min, Volume=sum"]
    Agg --> BulkLoad["Bulk-load existing weekly_prices >= startDate into Map"]
    BulkLoad --> Upsert["Update existing Monday rows in-place; append new Monday rows"]
    Upsert --> SaveW["weeklyPriceRepository.saveAll(weeklyPricesToSave)"]
    SaveW --> WNext
    WNext -- Yes --> WLoop
    WNext -- No --> WEnd["Step 6 Complete"]
```

---

## 5. Edge Cases & Timeframe Nuances

- **Market Holidays & Missing Trading Days:** No `market_holidays` table is queried (removed in migration `035`). On an exchange holiday, `expectedTradingDate` resolves to that weekday, Yahoo Finance returns no bar after `actualLatestDate`, `newDailyPriceData` is empty, and 0 rows are persisted cleanly without error.
- **Network / HTTP Failures:** `YahooFinanceClient` catches `RestClientException | IOException`, logs the failure, and returns an empty list (no automatic retry loop); the ticker will be retried on the next pipeline cycle.
- **Monday Holiday Weeks:** If Monday is a market holiday and the first trading day of the week is Tuesday, `WeeklyPriceCalculator` still keys the weekly candle to the **Monday anchor date** (`previousOrSame(DayOfWeek.MONDAY)`), using Tuesday's open as `priceOpen`.
- **In-Progress Trading Week Refresh:** During Monday–Friday (`isTradingWeekday = true`), `hasPendingWeeklyPrices()` returns `true` whenever any active ticker has daily bars on or after `currentWeekMonday`. Because `latestCalculatedDate` is already that Monday anchor, `WeeklyPriceCalculator` reloads that week's daily bars and updates the existing `WeeklyPrice` row in-place. On Saturday/Sunday, completed weeks are not reprocessed.
- **Zero-Volume vs. Zero-Price Bars:** `YahooResponseParser` allows `volume == 0` (common for indices or sparse tickers) while rejecting any bar where `open`, `high`, `low`, or `close <= 0`.
- **Stale Ticker Recovery:** Once `is_stale = true` is set due to a > 0.5% historical close drift, `YahooFinanceDownloader` permanently pauses that ticker until an operator invokes `DELETE /api/tickers/{symbol}/data` (`TickerResetController` → `TickerDataResetService`), which deletes `daily_trade_decisions`, all downstream analytics, and all weekly/daily prices for that ticker and resets `is_stale = false` for a clean full backfill.
