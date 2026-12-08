# AlphaFlow Pipeline Architecture Overview

## 1. Purpose & Role in Pipeline

The AlphaFlow technical analysis backend runs a deterministic, 13-step Spring Batch pipeline (`dailyPipelineJob`) that transforms raw end-of-day OHLCV market quotes into daily analytics, weekly analytics, and daily trade decisions:

- **Phase 1 — Daily Analysis (Steps 1–6):** Ingests end-of-day bars from Yahoo Finance into `daily_prices`, computes Daily Market Structures (Dow-ATR swings and point-in-time trends), then computes Daily Support & Resistance zones, Daily Candlestick Patterns, Daily Technical Indicators, and Daily Chart Patterns.
- **Phase 2 — Weekly Analysis (Steps 7–12):** Aggregates daily bars into Monday-keyed weekly candles in `weekly_prices`, computes Weekly Market Structures, then computes Weekly Support & Resistance zones, Weekly Candlestick Patterns, Weekly Technical Indicators, and Weekly Chart Patterns.
- **Phase 3 — Decision Synthesis (Step 13):** Synthesizes Weekly MACD, Daily Stochastic, Daily RSI, Daily EMA alignment, and Daily Volume confirmation into immutable daily `BUY` / `SELL` / `HOLD` verdicts and conviction levels in `daily_trade_decisions`.

### Pipeline Stage Index

| Step | Step Name | Implementation (`PipelineJob`) | Timeframe | Detailed Guide |
| :--- | :--- | :--- | :--- | :--- |
| 1 | `DOWNLOAD_DAILY_PRICE` | `YahooFinanceDownloader` | `null` (Daily) | [Price Ingestion & Aggregation](./price-ingestion.md) |
| 2 | `CALCULATE_DAILY_MARKET_STRUCTURE` | `MarketStructureCalculator` | `DAILY` | [Support & Resistance](./support-resistance.md) / [Chart Patterns](./chart-patterns.md) |
| 3 | `CALCULATE_DAILY_SUPPORT_RESISTANCE` | `SupportResistanceCalculator` | `DAILY` | [Support & Resistance](./support-resistance.md) |
| 4 | `CALCULATE_DAILY_CANDLESTICK_PATTERN` | `CandlestickPatternCalculator` | `DAILY` | [Candlestick Patterns](./candlestick-patterns.md) |
| 5 | `CALCULATE_DAILY_INDICATOR` | `IndicatorCalculator` | `DAILY` | [Technical Indicators](./indicators.md) |
| 6 | `CALCULATE_DAILY_CHART_PATTERN` | `ChartPatternCalculator` | `DAILY` | [Chart Patterns](./chart-patterns.md) |
| 7 | `CALCULATE_WEEKLY_PRICE` | `WeeklyPriceCalculator` | `null` (Weekly) | [Price Ingestion & Aggregation](./price-ingestion.md) |
| 8 | `CALCULATE_WEEKLY_MARKET_STRUCTURE` | `MarketStructureCalculator` | `WEEKLY` | [Support & Resistance](./support-resistance.md) / [Chart Patterns](./chart-patterns.md) |
| 9 | `CALCULATE_WEEKLY_SUPPORT_RESISTANCE` | `SupportResistanceCalculator` | `WEEKLY` | [Support & Resistance](./support-resistance.md) |
| 10 | `CALCULATE_WEEKLY_CANDLESTICK_PATTERN` | `CandlestickPatternCalculator` | `WEEKLY` | [Candlestick Patterns](./candlestick-patterns.md) |
| 11 | `CALCULATE_WEEKLY_INDICATOR` | `IndicatorCalculator` | `WEEKLY` | [Technical Indicators](./indicators.md) |
| 12 | `CALCULATE_WEEKLY_CHART_PATTERN` | `ChartPatternCalculator` | `WEEKLY` | [Chart Patterns](./chart-patterns.md) |
| 13 | `CALCULATE_TRADE_DECISION` | `TradeDecisionCalculator` | `null` (Multi-TF → Daily) | [Trade Decisions](./trade-decisions.md) |

### Downstream Consumers
All persisted analytics tables are served read-only by the `com.alphaflow.api` REST layer (`PriceController`, `SupportResistanceController`, `CandlestickPatternController`, `IndicatorController`, `ChartPatternController`, `TradeDecisionController`, `TickerController`, and `TickerResetController`).

---

## 2. Code Grounding & DB Entities

### Core Orchestration Classes
- **Bootstrap:** `com.alphaflow.AlphaFlowApp` (`@SpringBootApplication`, `@EnableScheduling`, `@EnableAsync`)
- **Scheduler:** `com.alphaflow.engine.schedulers.DailyScheduler`
  - `runScheduledUpdate()` — `@Scheduled(cron = "0 0 19 * * MON-FRI", zone = MarketConfig.TIMEZONE_NEW_YORK)`
  - `runOnStartup()` — `@Async @EventListener(ApplicationReadyEvent.class)`
  - `run()` — guarded by `AtomicBoolean running`, invokes `jobLauncher.run(dailyPipelineJob, jobParameters)`, formats elapsed time via Apache Commons Lang `DurationFormatUtils.formatDurationWords(...)`.
- **Job Definition:** `com.alphaflow.engine.configs.PipelineConfig`
  - Bean name: `DAILY_PIPELINE_JOB = "dailyPipelineJob"`
  - Transaction manager: `ResourcelessTransactionManager` (zero Spring Batch metadata tables in PostgreSQL; Spring Boot auto-configures the in-memory `JobRepository`).
  - Step ordering: `NavigableMap<Integer, Step> steps = new TreeMap<>()` assembled via `buildJob(...)` and `buildStep(...)`.
- **Job Contract:** `com.alphaflow.engine.pipeline.PipelineJob`
  - `String getJobName()`
  - `boolean shouldRun(Timeframe timeframe)`
  - `void execute(Timeframe timeframe)`
- **Deterministic Gating Helper:** `com.alphaflow.engine.calculators.PipelineGating` (`@UtilityClass`)
- **Market Calendar Constants:** `com.alphaflow.engine.configs.MarketConfig` (`America/New_York` close `16:00`, `Asia/Kolkata` close `15:30`)

### Relevant Configuration (`application.properties`)
| Property | Value / Role |
| :--- | :--- |
| `spring.batch.job.enabled` | `false` — disables Spring Batch auto-launch so `DailyScheduler.runOnStartup()` controls async startup execution. |
| `spring.datasource.url` | `jdbc:postgresql://${POSTGRES_HOST}:${POSTGRES_PORT}/${POSTGRES_DB}?reWriteBatchedInserts=true` |
| `spring.jpa.hibernate.ddl-auto` | `none` — schema migrations are strictly manual. |
| `spring.jpa.open-in-view` | `false` |
| `spring.jpa.properties.hibernate.jdbc.batch_size` | `100` (with `order_inserts=true`, `order_updates=true`, `batch_versioned_data=true`). |

### Database Entities & Persistence Architecture
- **Metadata tables (`GenerationType.IDENTITY`):** `tickers` (`Ticker`), `indicator_definitions` (`IndicatorDefinition`).
- **High-volume analytical tables (`GenerationType.SEQUENCE`, `INCREMENT BY 50`):**
  - `daily_prices`, `weekly_prices`
  - `daily_market_structures`, `weekly_market_structures`
  - `daily_support_resistances`, `weekly_support_resistances`
  - `daily_candlestick_patterns`, `weekly_candlestick_patterns`
  - `daily_indicators`, `weekly_indicators`
  - `daily_chart_patterns`, `weekly_chart_patterns`
  - `daily_trade_decisions`

---

## 3. Mathematical / Algorithmic Logic

### 3.1 Concurrency Guard & Unique Job Instance Generation
`DailyScheduler.run()` enforces single-flight execution across overlapping cron and startup triggers using lock-free compare-and-swap:

$$
\text{execute} \iff \text{running.compareAndSet}(\text{false}, \text{true})
$$

Each accepted run constructs a distinct `JobInstance` using `runTimestamp = System.currentTimeMillis()` in `JobParametersBuilder`. The `running` flag is always released in a `finally` block.

### 3.2 Fail-Safe Step Chaining
`PipelineConfig.buildJob(...)` orders steps deterministically using a `TreeMap<Integer, Step>` keyed `1..13` and chains every transition unconditionally:

```text
flow(step_1).on("*").to(step_2).on("*").to(step_3)...on("*").to(step_13).end().build()
```

Because `.on("*")` matches any `ExitStatus` (including `FAILED`), an unhandled exception inside any tasklet logs the error and marks that step `FAILED`, while all downstream steps continue to execute.

### 3.3 Existential Database Gating (`shouldRun`)
Before calling `job.execute(timeframe)`, every tasklet executes `job.shouldRun(timeframe)`. Each `PipelineJob` delegates to a single existential JPQL query (`SELECT CASE WHEN COUNT(tk) > 0 THEN true ELSE false END ...`) rather than loading entities into memory:

- **Daily Update Predicate (`PipelineGating.requiresDailyUpdate`):**
  $$\text{requiresDaily} = (d_{\text{source}} \neq \text{null}) \land (d_{\text{calc}} = \text{null} \lor d_{\text{calc}} < d_{\text{source}})$$
- **Weekly Update Predicate (`PipelineGating.requiresWeeklyUpdate`):**
  $$\text{requiresWeekly} = (d_{\text{weekly}} \neq \text{null}) \land \big(d_{\text{calc}} = \text{null} \lor d_{\text{calc}} < d_{\text{weekly}} \lor \text{isInProgressTradingWeek}(d_{\text{weekly}}, \text{today})\big)$$
- **In-Progress Trading Week (`PipelineGating.isInProgressTradingWeek`):**
  $$\text{isInProgress} = (\text{dow}(\text{today}) \notin \{\text{SAT}, \text{SUN}\}) \land (d_{\text{weekMonday}} = \text{monday}(\text{today}))$$

### 3.4 Per-Ticker Transactional Isolation (`REQUIRES_NEW`)
All six analytical calculators (`WeeklyPriceCalculator`, `SupportResistanceCalculator`, `CandlestickPatternCalculator`, `IndicatorCalculator`, `ChartPatternCalculator`, `TradeDecisionCalculator`) run under `ResourcelessTransactionManager` at the batch step level and isolate each ticker's database work using a `@Lazy` Spring AOP self-proxy:

```java
Calculator proxy = (self != null) ? self : this;
proxy.processTickerInRequiresNewTransaction(...); // @Transactional(propagation = Propagation.REQUIRES_NEW)
```

Each call is wrapped in `try / catch (Exception)` so a fault on one ticker rolls back only that ticker's transaction without aborting remaining tickers. `YahooFinanceDownloader` persists each ticker via direct repository calls (`saveAll` / `save`).

---

## 4. Code-Derived Mermaid Flowchart

### 4.1 Scheduler, Concurrency Guard & 11-Step Fail-Safe Batch Flow

```mermaid
flowchart TD
    Cron["Cron Trigger: 19:00 Mon-Fri America/New_York"] --> Run["DailyScheduler.run()"]
    Startup["ApplicationReadyEvent (@Async)"] --> Run

    Run --> CAS{"running.compareAndSet(false, true)?"}
    CAS -- No --> Skip["Log warning and return"]
    CAS -- Yes --> Params["Build JobParameters (runTimestamp = currentTimeMillis)"]
    Params --> Launch["jobLauncher.run(dailyPipelineJob, params)"]

    subgraph DailyPhase["Phase 1: Daily Analysis (Steps 1-5)"]
        S1["Step 1: DOWNLOAD_DAILY_PRICE (YahooFinanceDownloader)"]
        S2["Step 2: CALCULATE_DAILY_SUPPORT_RESISTANCE"]
        S3["Step 3: CALCULATE_DAILY_CANDLESTICK_PATTERN"]
        S4["Step 4: CALCULATE_DAILY_INDICATOR"]
        S5["Step 5: CALCULATE_DAILY_CHART_PATTERN"]
        S1 -->|"on('*')"| S2
        S2 -->|"on('*')"| S3
        S3 -->|"on('*')"| S4
        S4 -->|"on('*')"| S5
    end

    subgraph WeeklyPhase["Phase 2: Weekly Analysis (Steps 6-10)"]
        S6["Step 6: CALCULATE_WEEKLY_PRICE (WeeklyPriceCalculator)"]
        S7["Step 7: CALCULATE_WEEKLY_SUPPORT_RESISTANCE"]
        S8["Step 8: CALCULATE_WEEKLY_CANDLESTICK_PATTERN"]
        S9["Step 9: CALCULATE_WEEKLY_INDICATOR"]
        S10["Step 10: CALCULATE_WEEKLY_CHART_PATTERN"]
        S6 -->|"on('*')"| S7
        S7 -->|"on('*')"| S8
        S8 -->|"on('*')"| S9
        S9 -->|"on('*')"| S10
    end

    subgraph DecisionPhase["Phase 3: Decision Synthesis (Step 11)"]
        S11["Step 11: CALCULATE_TRADE_DECISION (TradeDecisionCalculator)"]
    end

    Launch --> S1
    S5 -->|"on('*')"| S6
    S10 -->|"on('*')"| S11
    S11 --> Finally["finally: running.set(false) and log elapsed duration"]
```

### 4.2 Standard Tasklet Execution & Per-Ticker Isolation Flow

```mermaid
flowchart TD
    Start["PipelineConfig.buildStep() Tasklet Invoked"] --> Gate{"job.shouldRun(timeframe)?"}
    Gate -- No --> LogSkip["Log step skipped: all active tickers up to date"]
    LogSkip --> Done["Return RepeatStatus.FINISHED"]
    Gate -- Yes --> Exec["job.execute(timeframe)"]
    Exec --> Loop["Iterate target active tickers"]
    Loop --> Proxy["Call selfProxy.processTicker() (@Transactional REQUIRES_NEW)"]
    Proxy --> Next{"More tickers?"}
    Next -- Yes --> Loop
    Next -- No --> Done
    Exec -- "Unhandled Exception" --> LogErr["Log step error and rethrow (step FAILED; on('*') continues)"]
```

---

## 5. Edge Cases & Timeframe Nuances

- **Overlap Protection:** If a startup backfill is still running when the 19:00 ET cron fires (or vice versa), `running.compareAndSet(false, true)` immediately skips the second invocation with a warning log.
- **Explicit Timeframe Validation:** Every dual-timeframe calculator branches strictly on `if (timeframe == Timeframe.DAILY)` and `else if (timeframe == Timeframe.WEEKLY)`, logging an error and throwing `IllegalArgumentException("Unsupported timeframe: " + timeframe)` in the terminal `else` branch.
- **Daily Pending-Only vs. Weekly Active-Ticker Iteration:** Daily analytical calculators (`SupportResistanceCalculator`, `CandlestickPatternCalculator`, `ChartPatternCalculator`) query only pending tickers (`findTickersWithPending...()`) during `execute(Timeframe.DAILY)` to avoid wasted transactions on up-to-date markets, while `execute(Timeframe.WEEKLY)` evaluates active tickers to support mid-week Monday-keyed refreshes.
- **In-Progress Weekly Refreshes (Mon–Fri):** Because a weekly bar accumulates new daily closes from Monday through Friday under the same Monday anchor `price_date`, weekly steps re-run on trading weekdays and atomically delete/re-insert (`SupportResistance`, `Candlestick`, `ChartPattern`) or numerically diff and update in-place (`WeeklyPrice`, `WeeklyIndicator`). On Saturday/Sunday, `isTradingWeekday` is `false`, so completed weeks are skipped once calculated.
- **Zero Spring Batch DB Metadata:** Because `ResourcelessTransactionManager` and the in-memory `JobRepository` are used, job execution history does not persist across JVM restarts; idempotency is guaranteed entirely by the domain tables and repository gating queries.
