# Trade Decision Engine

## 1. Purpose & Role in Pipeline

The Trade Decision stage synthesizes multi-timeframe indicator signals, daily candlestick patterns, and daily volume confirmation into an actionable daily `BUY`, `SELL`, or `HOLD` verdict with an accompanying conviction level (`HIGH`, `CAUTIOUS`, or `null` / N/A):

- **Step 13 (`CALCULATE_TRADE_DECISION` — `TradeDecisionCalculator`):** Runs as the terminal step of `dailyPipelineJob` after all Daily and Weekly analytics have completed. Evaluates **5 strict-consensus `SIGNAL` rules** (Weekly MACD, Daily Stochastic, Daily RSI, Daily EMA Alignment, Daily Candlestick Pattern) plus **1 `CONFIRMATION` rule** (Daily Volume vs. 20-day Volume SMA) and persists immutable daily snapshots into `daily_trade_decisions` with full per-rule JSONB audit trails (`rule_details`).

### Upstream & Downstream Dependencies
- **Upstream:**
  - `daily_prices` (Step 1) — `DailyCandleSnapshot(open, high, low, close, volume)` for volume direction, OHLC breakdown, and candlestick context.
  - `daily_market_structures` (Step 2) — persisted point-in-time `DowTrend` (`UPTREND`, `DOWNTREND`, `SIDEWAYS`) for Bottom/Top candlestick gating.
  - `daily_candlestick_patterns` (Step 4) — persisted daily `CandlestickPattern` detections.
  - `daily_indicators` (Step 5) — `STOCHASTIC(14,3,3)`, `RSI(14)`, `EMA(5, 13, 26)`, `SMA(VOLUME, 20)`.
  - `weekly_indicators` (Step 11) — `MACD(12, 26, 9)` aligned to each evaluation date's Monday week anchor.
  - `indicator_definitions` — dynamically resolved via `IndicatorDefinitions` (including `upperBand` / `lowerBand` oscillator thresholds).
- **Downstream:**
  - `GET /api/tickers/{symbol}/trade-decisions?page=0&size=250` (`TradeDecisionController` → `TradeDecisionService`, pure DB read-only).
  - `GET /api/tickers` and `GET /api/tickers/{symbol}` (`TickerController` → `TickerService`), which attach each ticker's latest `tradeDecision` and `tradeConviction` to `TickerDto`.

---

## 2. Code Grounding & DB Entities

### Source Classes & Helpers
| Component | Fully Qualified Class | Role |
| :--- | :--- | :--- |
| Calculator (`PipelineJob`) | `com.alphaflow.engine.calculators.TradeDecisionCalculator` | `shouldRun`, `execute`, per-ticker `REQUIRES_NEW` via `@Lazy` self-proxy (`computeTradeDecisionsForTicker`) |
| Context Builder | `com.alphaflow.engine.decisions.TradeDecisionContextBuilder` | Resolves `OscillatorBands` and aligns daily/weekly indicator tails per `evaluationDate` |
| Rule Aggregator | `com.alphaflow.engine.decisions.TradeDecisionEvaluator` | Executes all `TradeRule`s in `@Order` sequence; enforces strict `SIGNAL` consensus and `CONFIRMATION` conviction |
| Rule Contract | `com.alphaflow.engine.decisions.traderules.TradeRule` | `@FunctionalInterface` (`evaluate(TradeDecisionContext)`, default `TradeRuleCategory.SIGNAL`) |
| Signal Rules (`@Order(1..4, 6)`) | `WeeklyMacdTradeRule`, `DailyStochasticTradeRule`, `DailyRsiTradeRule`, `DailyEmaAlignmentTradeRule`, `DailyCandlestickTradeRule` | Five mandatory consensus `SIGNAL` rules |
| Confirmation Rule (`@Order(5)`) | `DailyVolumeTradeRule` | `TradeRuleCategory.CONFIRMATION` conviction modifier |
| Definition Cache | `com.alphaflow.engine.calculators.cache.IndicatorDefinitions` | `getUniqueDefinition(...)`, `getDefinitionsSortedByPeriod(..., 3)` |
| Internal Models | `TradeDecisionContext`, `TradeDecisionEvaluation`, `TradeDecisionSeriesBundle`, `TradeRuleResult`, `DailyCandleSnapshot`, `EmaSeriesWindow`, `OscillatorBands` | Immutable evaluation records |
| Shared Enums | `TradeAction`, `TradeConviction`, `TradeRuleCategory`, `TradeRuleCondition`, `TradeRuleValueKey` | Located in `com.alphaflow.common.enums` |

### Key Constants (`TradeDecisionCalculator` & Rules)
| Constant | Value | Meaning |
| :--- | :--- | :--- |
| `JOB_NAME` / `STEP_CALCULATE_TRADE_DECISION` | `"CALCULATE_TRADE_DECISION"` | Pipeline step name (runs with `timeframe = null`). |
| `DAILY_LOOKBACK_BUFFER_DAYS` | `30` | Calendar-day buffer loaded before `lastComputedDate` to satisfy 4-bar EMA lookback across weekends/holidays. |
| `WEEKLY_LOOKBACK_BUFFER_WEEKS` | `12` | Calendar-week buffer loaded before `lastComputedDate` for 2-bar Weekly MACD context. |
| `EXPECTED_EMA_DEFINITIONS` | `3` | Exact count of `EMA(CLOSE)` definitions required (sorted ascending into `fast`, `medium`, `slow`). |
| `CROSSOVER_LOOKBACK_CANDLES` | `3` | Recent crossover window in `DailyEmaAlignmentTradeRule` (`REQUIRED_BARS = 4`). |

### Database Entities & Tables
| Entity | Table | Primary Key | Constraints & Columns |
| :--- | :--- | :--- | :--- |
| `DailyTradeDecision` | `daily_trade_decisions` | `daily_trade_decision_id` (`SEQUENCE`, `daily_trade_decisions_seq` inc 50) | `uk_daily_trade_decisions_ticker_date (ticker_id, price_date)`; columns: `ticker_id` (`ON DELETE CASCADE`), `price_date`, `decision VARCHAR(16) NOT NULL`, `conviction VARCHAR(16)` (nullable), `rule_details JSONB NOT NULL` (`List<TradeRuleDetail>`), `created_at TIMESTAMPTZ` |

---

## 3. Mathematical / Algorithmic Logic

### 3.1 Context Alignment & Incremental Immutability
1. **Existential Gating (`hasPendingTradeDecisions`):** Returns `true` iff any active, non-stale ticker (`isActive = true AND isStale = false`) has at least one `DailyIndicator`, one `WeeklyIndicator`, and one `DailyMarketStructure`, AND either has no `DailyTradeDecision` rows or `MAX(dtd.priceDate) < MAX(di.priceDate)`.
2. **Strict Immutability:** `TradeDecisionCalculator` loads `lastComputedDate = findTopByTickerOrderByPriceDateDesc(ticker)` and evaluates only candidate dates strictly after `lastComputedDate` (`dailyStochasticByDate.navigableKeySet().tailSet(lastComputedDate, false)`). Completed daily decisions are never overwritten.
3. **Multi-Timeframe Alignment (`TradeDecisionContextBuilder.buildContext`):**
   - **Weekly MACD:** Computes `weekMonday = evaluationDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))` and extracts the last `2` weekly MACD rows with `priceDate <= weekMonday` (allowing Monday–Friday daily evaluations to read the current in-progress weekly MACD bar).
   - **Daily Series:** Requires an exact bar at `evaluationDate` (otherwise returns empty list) and extracts the trailing `REQUIRED_BARS` window (`2` for Stochastic/RSI, `4` for Fast/Medium/Slow EMAs, `1` for Volume SMA & Candle).

### 3.2 Individual Rule Specifications (`@Order(1)` – `@Order(6)`)

| Order | Rule (`RULE_NAME`) | Category | Bars | Exact Conditions & Emitted `TradeRuleCondition` |
| :---: | :--- | :--- | :---: | :--- |
| 1 | `WeeklyMacdTradeRule` (`WEEKLY_MACD`) | `SIGNAL` | 2 | 1) $\text{prevMacd} \le \text{prevSignal} \land \text{macd} > \text{signal}$ → `BUY` (`MACD_POSITIVE_CROSSOVER`)<br>2) $\text{prevMacd} \ge \text{prevSignal} \land \text{macd} < \text{signal}$ → `SELL` (`MACD_NEGATIVE_CROSSOVER`)<br>3) $\text{macd} > \text{prevMacd}$ → `BUY` (`MACD_UPTICK`)<br>4) $\text{macd} < \text{prevMacd}$ → `SELL` (`MACD_DOWNTICK`)<br>5) Otherwise → `HOLD` (`null`) |
| 2 | `DailyStochasticTradeRule` (`DAILY_STOCHASTIC`) | `SIGNAL` | 2 | Uses `upperBand` (seeded `80`) & `lowerBand` (seeded `20`):<br>1) $K > D \land K < U$ → `BUY` (`STOCHASTIC_POSITIVE_CROSSOVER`); $K > D \land K \ge U$ → `HOLD` (`STOCHASTIC_OVERBOUGHT`)<br>2) $K < D \land K > L$ → `SELL` (`STOCHASTIC_NEGATIVE_CROSSOVER`); $K < D \land K \le L$ → `HOLD` (`STOCHASTIC_OVERSOLD`)<br>3) $K = D$ → `HOLD` (`null`) |
| 3 | `DailyRsiTradeRule` (`DAILY_RSI`) | `SIGNAL` | 2 | Uses `upperBand` (seeded `70`) & `lowerBand` (seeded `30`):<br>1) $\text{rsi} > \text{prevRsi} \land \text{rsi} < U$ → `BUY` (`RSI_UPTICK`); $\text{rsi} > \text{prevRsi} \land \text{rsi} \ge U$ → `HOLD` (`RSI_OVERBOUGHT`)<br>2) $\text{rsi} < \text{prevRsi} \land \text{rsi} > L$ → `SELL` (`RSI_DOWNTICK`); $\text{rsi} < \text{prevRsi} \land \text{rsi} \le L$ → `HOLD` (`RSI_OVERSOLD`)<br>3) $\text{rsi} = \text{prevRsi}$ → `HOLD` (`null`) |
| 4 | `DailyEmaAlignmentTradeRule` (`DAILY_EMA`) | `SIGNAL` | 4 | Let $G \iff \text{fast} > \text{med} > \text{slow}$ and $D \iff \text{fast} < \text{med} < \text{slow}$.<br>Let $\text{PCO}$ hold if $\text{fast}_{\text{cur}} > x_{\text{cur}}$ and $\exists i \in \{1,2,3\}: \text{fast}_{i-1} \le x_{i-1} \land \text{fast}_i > x_i$ for $x \in \{\text{med}, \text{slow}\}$; $\text{NCO}$ symmetrically.<br>1) $(G \lor \text{PCO}) \land \neg(D \lor \text{NCO})$ → `BUY` (`EMA_GOLDEN_CROSSOVER` if $G$, else `EMA_POSITIVE_CROSSOVER`)<br>2) $(D \lor \text{NCO}) \land \neg(G \lor \text{PCO})$ → `SELL` (`EMA_DEATH_CROSSOVER` if $D$, else `EMA_NEGATIVE_CROSSOVER`)<br>3) Otherwise (neither or conflicting) → `HOLD` (`null`) |
| 5 | `DailyVolumeTradeRule` (`DAILY_VOLUME`) | `CONFIRMATION` | 1 | 1) $\text{vol} \le 0$ → `notApplicable` (`action = null`, `sufficientData = true`)<br>2) $\text{vol} > \text{volSma} \land C > O$ → `BUY` (`VOLUME_GREEN_HEAVY`)<br>3) $\text{vol} > \text{volSma} \land C < O$ → `SELL` (`VOLUME_RED_HEAVY`)<br>4) Otherwise ($\text{vol} \le \text{volSma}$ or $C = O$) → `HOLD` (`null`) |
| 6 | `DailyCandlestickTradeRule` (`DAILY_CANDLESTICK`) | `SIGNAL` | 1 | Reads persisted `daily_candlestick_patterns` + `daily_market_structures.trend` (requires OHLC & non-null trend; empty patterns → `HOLD`):<br>1) **Buy setups** (precedence: `MORNING_STAR` > `MORNING_DOJI_STAR` > `BULLISH_ENGULFING` > `PIERCING_LINE` > `BULLISH_HARAMI` [Bottom] > `BULLISH_MARUBOZU` > `HAMMER` [Bottom] > `INVERTED_HAMMER` [Bottom]), where Bottom $\iff \text{trend} = \text{DOWNTREND}$.<br>2) **Sell setups** (precedence: `EVENING_STAR` > `EVENING_DOJI_STAR` > `BEARISH_ENGULFING` > `DARK_CLOUD_COVER` > `HANGING_MAN` [Top] > `BEARISH_HARAMI` [Top] > `BEARISH_MARUBOZU` > `SHOOTING_STAR` [Top]), where Top $\iff \text{trend} = \text{UPTREND}$.<br>3) Conflicting Buy + Sell or zero eligible patterns → `HOLD` (`null`). |

### 3.3 Strict Consensus & Conviction Synthesis (`TradeDecisionEvaluator`)
If **any** rule (signal or confirmation) returns `sufficientData = false`, the evaluator returns `Optional.empty()` and skips persisting a decision for that date. Otherwise, over all `SIGNAL` rules $S$ and applicable `CONFIRMATION` rules $C_{\text{app}} = \{r \in C \mid r.\text{action} \neq \text{null}\}$:

$$
\text{Decision} = \begin{cases}
\text{BUY} & \text{if } \forall r \in S,\; r.\text{action} = \text{BUY} \\
\text{SELL} & \text{if } \forall r \in S,\; r.\text{action} = \text{SELL} \\
\text{HOLD} & \text{otherwise}
\end{cases}
$$

$$
\text{Conviction} = \begin{cases}
\text{null} & \text{if } \text{Decision} = \text{HOLD} \lor C_{\text{app}} = \emptyset \\
\text{HIGH} & \text{if } \forall r \in C_{\text{app}},\; r.\text{action} = \text{Decision} \\
\text{CAUTIOUS} & \text{otherwise}
\end{cases}
$$

---

## 4. Code-Derived Mermaid Flowchart

### 4.1 Pipeline Execution & Multi-Timeframe Context Alignment

```mermaid
flowchart TD
    Start["Step 11: CALCULATE_TRADE_DECISION (TradeDecisionCalculator)"] --> Gate{"dailyTradeDecisionRepository.hasPendingTradeDecisions()?"}
    Gate -- No --> Skip["Skip step (all active non-stale tickers up to date)"]
    Gate -- Yes --> LoadPending["Load findTickersWithPendingTradeDecisions()"]
    LoadPending --> TickerLoop["For each pending ticker (REQUIRES_NEW via self-proxy)"]
    TickerLoop --> Defs["Resolve IndicatorDefinitions: MACD(W), STO, RSI, 3x EMA, SMA(VOL) & OscillatorBands"]
    Defs --> LastDate["Query lastComputedDate = findTopByTickerOrderByPriceDateDesc()"]
    LastDate --> LoadSeries["Load daily indicators, candles, patterns & trends (>= last-30d) and weekly MACD (>= last-12w)"]
    LoadSeries --> CandDates["Candidate dates = dailyStochasticByDate.tailSet(lastComputedDate, false)"]
    CandDates --> DateLoop["For each evaluationDate"]
    DateLoop --> BuildCtx["Build TradeDecisionContext (weekly MACD <= weekMonday; exact daily tails, patterns & trend)"]
    BuildCtx --> Eval["TradeDecisionEvaluator.evaluate(context)"]
    Eval --> Present{"Optional present (all 6 rules sufficientData)?"}
    Present -- Yes --> Collect["Append DailyTradeDecision with rule_details JSONB"]
    Present -- No --> NextDate{"More dates?"}
    Collect --> NextDate
    NextDate -- Yes --> DateLoop
    NextDate -- No --> Save{"decisionsToSave non-empty?"}
    Save -- Yes --> BatchSave["dailyTradeDecisionRepository.saveAll(decisionsToSave)"]
    Save -- No --> NextTicker{"More tickers?"}
    BatchSave --> NextTicker
    NextTicker -- Yes --> TickerLoop
    NextTicker -- No --> End["Step 11 Complete"]
```

### 4.2 Five-Rule Strict Consensus & Conviction Decision Flow

```mermaid
flowchart TD
    Ctx["TradeDecisionContext (evaluationDate)"] --> R1["Order 1: WeeklyMacdTradeRule (SIGNAL, 2 bars)"]
    Ctx --> R2["Order 2: DailyStochasticTradeRule (SIGNAL, 2 bars)"]
    Ctx --> R3["Order 3: DailyRsiTradeRule (SIGNAL, 2 bars)"]
    Ctx --> R4["Order 4: DailyEmaAlignmentTradeRule (SIGNAL, 4 bars)"]
    Ctx --> R5["Order 5: DailyVolumeTradeRule (CONFIRMATION, 1 bar)"]

    R1 --> Suff{"All 5 rules sufficientData == true?"}
    R2 --> Suff
    R3 --> Suff
    R4 --> Suff
    R5 --> Suff

    Suff -- No --> Empty["Return Optional.empty() (skip date)"]
    Suff -- Yes --> Consensus{"All 4 SIGNAL rules unanimous?"}

    Consensus -- "All BUY" --> Buy["Decision = BUY"]
    Consensus -- "All SELL" --> Sell["Decision = SELL"]
    Consensus -- "Mixed or any HOLD" --> Hold["Decision = HOLD; Conviction = null"]

    Buy --> AppCheck{"Any applicable CONFIRMATION rule (action != null)?"}
    Sell --> AppCheck

    AppCheck -- "No (e.g., volume <= 0)" --> NullConv["Conviction = null (UI: N/A)"]
    AppCheck -- Yes --> Agree{"All applicable confirmations match Decision?"}
    Agree -- Yes --> High["Conviction = HIGH"]
    Agree -- No --> Cautious["Conviction = CAUTIOUS"]
```

---

## 5. Edge Cases & Timeframe Nuances

- **Zero-Volume Instruments (Indices / Sparse Symbols):** When `DailyCandleSnapshot.volume <= 0`, `DailyVolumeTradeRule` returns `notApplicable` (`action = null`, `sufficientData = true`) rather than blocking evaluation or penalizing conviction; `TradeDecisionEvaluator` excludes `null`-action confirmations and stores `conviction = null` (displayed as `N/A` in the UI).
- **Overbought / Oversold Guardrails:** Even when Stochastic (`K > D`) or RSI (`rsi > prevRsi`) shows bullish momentum, breaching `upperBand` (`>= 80` / `>= 70`) forces `HOLD` with `STOCHASTIC_OVERBOUGHT` / `RSI_OVERBOUGHT` (and symmetrically `<= 20` / `<= 30` forces `HOLD` with `*_OVERSOLD`), preventing late chase entries.
- **Conflicting EMA Signals:** If a fast-moving whip triggers both `buySignal` and `sellSignal` within the 3-candle crossover window, `DailyEmaAlignmentTradeRule` explicitly requires mutual exclusion (`buySignal && !sellSignal` / `sellSignal && !buySignal`) and falls back to `HOLD`.
- **Single-Timeframe Step with Multi-Timeframe Inputs:** Step 11 is registered with `timeframe = null` because it produces only `daily_trade_decisions` rows, yet it synthesizes both daily (`STOCHASTIC`, `RSI`, `EMA`, `SMA(VOLUME)`) and weekly (`MACD`) indicators aligned via `previousOrSame(DayOfWeek.MONDAY)`.
- **Completed Daily Immutability vs. Stale Ticker Reset:** Unlike weekly analytical steps, completed `daily_trade_decisions` rows are immutable once written (`tailSet(lastComputedDate, false)`). When a ticker is flagged `is_stale = true` due to a corporate action and reset via `DELETE /api/tickers/{symbol}/data` (`TickerResetController` → `TickerDataResetService`), `daily_trade_decisions` is purged first so decisions are cleanly regenerated from the refreshed history.
- **Fail-Fast Configuration Validation:** Missing or duplicate `IndicatorDefinition` rows (`getUniqueDefinition`, `getDefinitionsSortedByPeriod(..., 3)`) or missing/invalid `upperBand` / `lowerBand` (`lowerBand >= upperBand`) throw `IllegalStateException` immediately without silent defaults.
