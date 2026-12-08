# Technical Indicators Engine

## 1. Purpose & Role in Pipeline

The Technical Indicators stage computes all configured indicator definitions (`IndicatorDefinition` rows in PostgreSQL) for active tickers across both timeframes:

- **Step 4 (`CALCULATE_DAILY_INDICATOR`):** Computes daily indicator series from `daily_prices` into `daily_indicators`.
- **Step 9 (`CALCULATE_WEEKLY_INDICATOR`):** Computes (or refreshes mid-week) weekly indicator series from `weekly_prices` into `weekly_indicators`.

The engine supports **6 indicator types** (`SMA`, `EMA`, `RSI`, `MACD`, `STOCHASTIC`, `BB`) with **stateful incremental resume** (`state JSONB` at 12-decimal internal precision), **$O(1)$ rolling sums** for stateless indicators, **bulk read-only self-proxy pre-loading** (eliminating $N+1$ queries), and **numerical `BigDecimal.compareTo` diffing** for idempotent mid-week updates.

### Upstream & Downstream Dependencies
- **Upstream:** `daily_prices` (Step 1), `weekly_prices` (Step 6), and `indicator_definitions` metadata table.
- **Downstream:**
  - Step 11 (`TradeDecisionCalculator`), which reads `daily_indicators` (`STOCHASTIC`, `RSI`, `EMA`, `SMA(VOLUME)`), `weekly_indicators` (`MACD`), and oscillator band parameters from `IndicatorDefinitions`.
  - REST endpoints `GET /api/indicator-definitions` and `GET /api/tickers/{symbol}/indicators?timeframe={DAILY|WEEKLY}&page=0&size=250` (`IndicatorController` → `IndicatorService`, size clamped `[1, 1000]` via `PaginationConstants`). Note that `state JSONB` is strictly internal and is never exposed in REST DTOs (`IndicatorPointDto` exposes only `date` and `values`).

---

## 2. Code Grounding & DB Entities

### Source Classes
| Component | Fully Qualified Class | Role |
| :--- | :--- | :--- |
| Calculator (`PipelineJob`) | `com.alphaflow.engine.calculators.IndicatorCalculator` | Bulk anchor/tail pre-loading (`@Transactional(readOnly = true)` via self-proxy) + per-ticker `REQUIRES_NEW` persistence |
| Incremental Planner | `com.alphaflow.engine.calculators.IndicatorIncrementalPlanner` | Tail-window eligibility, 4-case update planning, `BigDecimal.compareTo` numerical diffing |
| Indicator Contract | `com.alphaflow.engine.indicators.Indicator` | `compute`, `isStateful`, `requiredLookback`, `hasCompleteState`, `computeStateful` |
| Registry | `com.alphaflow.engine.indicators.utils.IndicatorRegistry` | `EnumMap<IndicatorType, Indicator>` auto-wired from Spring beans |
| Math & EMA Helpers | `IndicatorMath`, `EmaAccumulator` | `INTERNAL_SCALE = 12`, `PUBLISHED_SCALE = 4`, `HALF_UP`, seeded/fresh EMA accumulator |
| Indicator Implementations | `SmaIndicator`, `EmaIndicator`, `RsiIndicator`, `MacdIndicator`, `StochasticIndicator`, `BollingerBandsIndicator` | Pure, stateless or stateful indicator computation classes in `com.alphaflow.engine.indicators` |
| Planning DTOs | `IndicatorParams`, `IndicatorAnchor`, `IndicatorComputationPoint`, `TickerIndicatorPlan`, `PriceBar` | Immutable planning & computation records |

### Database Entities, Tables & Enums
| Entity | Table | Primary Key | Key Columns & Constraints |
| :--- | :--- | :--- | :--- |
| `IndicatorDefinition` | `indicator_definitions` | `indicator_definition_id` (`IDENTITY`) | `indicator_type VARCHAR(32)`, `source VARCHAR(16)`, `params JSONB` |
| `DailyIndicator` | `daily_indicators` | `daily_indicator_id` (`SEQUENCE`, `daily_indicators_seq` inc 50) | `ticker_id`, `indicator_definition_id`, `price_date`, `values JSONB NOT NULL`, `state JSONB` (nullable); `uk_daily_indicators (ticker_id, indicator_definition_id, price_date)` |
| `WeeklyIndicator` | `weekly_indicators` | `weekly_indicator_id` (`SEQUENCE`, `weekly_indicators_seq` inc 50) | Same schema + `uk_weekly_indicators (ticker_id, indicator_definition_id, price_date)` |

- **Enums:** `IndicatorType` (`SMA`, `EMA`, `RSI`, `MACD`, `STOCHASTIC`, `BB`), `PriceSource` (`CLOSE`, `VOLUME`), `IndicatorParamKey` (`period`, `fast`, `slow`, `signal`, `k`, `kSmooth`, `dSmooth`, `stdDev`, `upperBand`, `lowerBand`), `IndicatorValueKey` (`value`, `macd`, `signal`, `histogram`, `k`, `d`, `upper`, `middle`, `lower`, `bandwidth`), `IndicatorStateKey` (`ema`, `fastEma`, `slowEma`, `signalEma`, `avgGain`, `avgLoss`, `priceClose`).
- **Seeded Definitions (`database/data/seed_data.sql`):** `EMA(CLOSE, period=5)`, `EMA(CLOSE, period=13)`, `EMA(CLOSE, period=26)`, `RSI(CLOSE, period=14, upperBand=70, lowerBand=30)`, `STOCHASTIC(CLOSE, k=14, kSmooth=3, dSmooth=3, upperBand=80, lowerBand=20)`, `SMA(VOLUME, period=20)`, `MACD(CLOSE, fast=12, slow=26, signal=9)`, `BB(CLOSE, period=20, stdDev=2)`.

---

## 3. Mathematical / Algorithmic Logic

All intermediate divisions and recursive states use `INTERNAL_SCALE = 12` (`RoundingMode.HALF_UP`); published `values JSONB` entries are rounded to `PUBLISHED_SCALE = 4`.

### 3.1 Orchestration & Stateful Incremental Resume (`IndicatorIncrementalPlanner`)
1. **Bulk Anchor Pre-Load:** One native SQL window query (`ROW_NUMBER() OVER (PARTITION BY ticker_id, indicator_definition_id ORDER BY price_date DESC) <= 2`) loads `(latest, previous)` (`IndicatorAnchor`) for all active tickers in a single `@Transactional(readOnly = true)` self-proxy call.
2. **Tail-Window Eligibility (`canUseTailWindow`):** A ticker qualifies for a bounded bulk tail-bar load (`tailLimit = maxFiniteLookback + MAX_TAIL_NEW_BARS`, where `MAX_TAIL_NEW_BARS = 30`) iff every definition has a latest anchor, complete required state (`previous.state` for weekly mid-week, `latest.state` otherwise), and date gap $\le 30$ days (daily) or $\le 30$ weeks (weekly).
3. **4-Case Update Logic (`collectDefinitionUpdates`):**
   - **Case 1 (Cold Start):** No anchor exists → full `computeStateful(bars, params, source, null)` and insert all points.
   - **Case 2 (Weekly Mid-Week Upsert, `latest.priceDate == maxPriceDate`):** Stateful indicators resume from `previous.state` on `List.of(bars.getLast())` (never compounding onto week $t$'s own state); stateless indicators slice `requiredLookback` tail bars. Existing row is updated in-place **only if** `values` or `state` differs numerically via `BigDecimal.compareTo(...) == 0`.
   - **Case 3 (New Bars, `maxPriceDate > latest.priceDate`):** Stateful indicators resume from `latest.state` on bars strictly after `lastDate`; stateless indicators slice `requiredLookback - 1` context bars plus new bars. If a stateful row lacks complete `state` (legacy backfill), full history is computed to backfill `latest.state` in-place and insert new rows.
   - **Case 4 (Same-Day Legacy State Backfill):** If `isStateful` and `!hasCompleteState(latest.state)`, full history backfills `latest.state` in-place.

### 3.2 Indicator Mathematical Definitions

#### 1. Simple Moving Average (`SmaIndicator` — Stateless)
- **Params:** `period` ($N \ge 1$); `requiredLookback = N`.
- **Formula:** Maintained in $O(1)$ per bar using a sliding `ArrayDeque` and running sum over $x_t = \text{bar.valueFor}(\text{source})$:
  $$\text{SMA}_t = \frac{1}{N} \sum_{j=t-N+1}^{t} x_j$$
- **Outputs:** `value`. **State:** `null`.

#### 2. Exponential Moving Average (`EmaIndicator` — Stateful)
- **Params:** `period` ($N \ge 1$); `requiredLookback = N`.
- **Formula (`EmaAccumulator`):** Weighting multiplier $\alpha = \frac{2}{N + 1}$.
  - Fresh seed at bar index $N - 1$: $\text{EMA}_{N-1} = \frac{1}{N}\sum_{j=0}^{N-1} x_j$.
  - Recursive step ($t \ge N$ or resumed from `state.ema`):
    $$\text{EMA}_t = \alpha \cdot x_t + (1 - \alpha) \cdot \text{EMA}_{t-1}$$
- **Outputs:** `value`. **State:** `ema` (scale 12).

#### 3. Relative Strength Index (`RsiIndicator` — Stateful)
- **Params:** `period` ($N \ge 1$, typically $14$); `requiredLookback = N + 1`.
- **Formula:** For each bar after `previousPrice`:
  $$\Delta_t = x_t - x_{t-1}, \qquad G_t = \max(\Delta_t, 0), \qquad L_t = \max(-\Delta_t, 0)$$
  - Seed after $N$ deltas: $\overline{G}_N = \frac{1}{N}\sum_{j=1}^{N} G_j$, $\overline{L}_N = \frac{1}{N}\sum_{j=1}^{N} L_j$.
  - Wilder smoothing ($t > N$ or resumed from state):
    $$\overline{G}_t = \frac{\overline{G}_{t-1} \cdot (N - 1) + G_t}{N}, \qquad \overline{L}_t = \frac{\overline{L}_{t-1} \cdot (N - 1) + L_t}{N}$$
  - Index value:
    $$\text{RSI}_t = \begin{cases} 100.0000 & \text{if } \overline{L}_t = 0 \\ 100 - \dfrac{100}{1 + \overline{G}_t / \overline{L}_t} & \text{if } \overline{L}_t > 0 \end{cases}$$
- **Outputs:** `value`. **State:** `avgGain`, `avgLoss`, `priceClose` (all 3 required for `hasCompleteState`).

#### 4. Moving Average Convergence Divergence (`MacdIndicator` — Stateful)
- **Params:** `fast` ($F$), `slow` ($S$), `signal` ($G$, default `9`); `requiredLookback = S + G - 1`.
- **Formula:** Three independent `EmaAccumulator` instances (`fast`, `slow`, `signal`):
  $$\text{MACD}_t = \text{EMA}_{F}(x_t) - \text{EMA}_{S}(x_t)$$
  $$\text{Signal}_t = \text{EMA}_{G}(\text{MACD}_t), \qquad \text{Histogram}_t = \text{MACD}_t - \text{Signal}_t$$
- **Outputs:** `macd` (emitted once both `fast` and `slow` are seeded); `signal` and `histogram` (emitted once `signal` EMA is seeded).
- **State:** `fastEma`, `slowEma`, and once seeded `signalEma` (all 3 required for `hasCompleteState`).

#### 5. Stochastic Oscillator (`StochasticIndicator` — Stateless)
- **Params:** `k` ($K$), `kSmooth` ($K_s$), `dSmooth` ($D_s$), all $\ge 1$; `requiredLookback = K + K_s + D_s - 2`. Always uses `high`, `low`, `close` (ignores `PriceSource`).
- **Formula:** Over the rolling $K$-bar window with $H_K = \max(\text{highs})$, $L_K = \min(\text{lows})$, $R_K = H_K - L_K$:
  $$\text{rawK}_t = \begin{cases} 0 & \text{if } R_K = 0 \\ \dfrac{C_t - L_K}{R_K} \times 100 & \text{if } R_K > 0 \end{cases}$$
  $$\%K_t = \text{SMA}_{K_s}(\text{rawK}_t), \qquad \%D_t = \text{SMA}_{D_s}(\%K_t)$$
- **Outputs:** `k` (starting at bar $K + K_s - 1$), `d` (starting at bar $K + K_s + D_s - 2$). **State:** `null`.

#### 6. Bollinger Bands (`BollingerBandsIndicator` — Stateless)
- **Params:** `period` ($N \ge 1$), `stdDev` ($m \ge 1$); `requiredLookback = N`.
- **Formula ($O(1)$ rolling sums):** Maintain sliding sums $S_1 = \sum x_j$ and $S_2 = \sum x_j^2$ over the $N$-bar window:
  $$\mu_t = \frac{S_1}{N}, \qquad \sigma_t^2 = \max\!\left(0,\; \frac{S_2}{N} - \mu_t^2\right), \qquad \sigma_t = \sqrt{\sigma_t^2} \quad (\text{precision } 16, \text{ HALF\_UP})$$
  $$\text{Upper}_t = \mu_t + m\sigma_t, \qquad \text{Middle}_t = \mu_t, \qquad \text{Lower}_t = \mu_t - m\sigma_t$$
  $$\text{Bandwidth}_t = \begin{cases} 0 & \text{if } \mu_t = 0 \\ \dfrac{\text{Upper}_t - \text{Lower}_t}{\mu_t} & \text{if } \mu_t \neq 0 \end{cases}$$
- **Outputs:** `upper`, `middle`, `lower`, `bandwidth`. **State:** `null`.

---

## 4. Code-Derived Mermaid Flowchart

### 4.1 Master Orchestration & Stateful Incremental Planning (`IndicatorCalculator`)

```mermaid
flowchart TD
    Start["Step 4 (DAILY) / Step 9 (WEEKLY): IndicatorCalculator"] --> Gate{"shouldRun(timeframe)?"}
    Gate -- No --> Skip["Skip step (all ticker x definition pairs up to date)"]
    Gate -- Yes --> LoadDefs["Load all IndicatorDefinitions & active tickers"]
    LoadDefs --> BulkAnchors["Self-proxy @Transactional(readOnly=true): load top-2 anchors per (ticker, def)"]
    BulkAnchors --> Plan["IndicatorIncrementalPlanner: classify tickers (skip / tail-window / full-history)"]
    Plan --> BulkTail["Self-proxy @Transactional(readOnly=true): bulk-load tail bars for eligible tickers"]
    BulkTail --> TickerLoop["For each planned ticker (REQUIRES_NEW via self-proxy)"]
    TickerLoop --> Bars{"preloadedTailBars != null?"}
    Bars -- Yes --> UseTail["Use preloaded tail bars"]
    Bars -- No --> LoadFull["Load full daily/weekly bar history"]
    UseTail --> DefLoop["For each IndicatorDefinition"]
    LoadFull --> DefLoop
    DefLoop --> CaseCheck{"Anchor state?"}
    CaseCheck -- "No anchor (Cold Start)" --> Cold["computeStateful(bars, null) -> insert all"]
    CaseCheck -- "WEEKLY & latest == maxDate" --> MidWeek["Resume from previous.state (or tail) -> update in-place on numerical diff"]
    CaseCheck -- "maxDate > latest" --> Inc["Resume from latest.state (or tail); fallback full history if state incomplete"]
    CaseCheck -- "Same-day & incomplete state" --> Backfill["Full history -> backfill latest.state in-place"]
    Cold --> SaveAll["Batch saveAll(toSave) for ticker"]
    MidWeek --> SaveAll
    Inc --> SaveAll
    Backfill --> SaveAll
    SaveAll --> NextTicker{"More tickers?"}
    NextTicker -- Yes --> TickerLoop
    NextTicker -- No --> End["Indicator Step Complete"]
```

### 4.2 SMA (`SmaIndicator`)

```mermaid
flowchart TD
    S0["Input: bars, period N, source"] --> S1["Init empty ArrayDeque window, runningSum = 0"]
    S1 --> S2["For each bar: val = bar.valueFor(source)"]
    S2 --> S3["Push val to window; runningSum += val"]
    S3 --> S4{"window.size() > N?"}
    S4 -- Yes --> S5["Pop oldest; runningSum -= oldest"]
    S4 -- No --> S6{"window.size() == N?"}
    S5 --> S6
    S6 -- Yes --> S7["Publish value = divide(runningSum, N) at scale 4"]
    S6 -- No --> S8{"More bars?"}
    S7 --> S8
    S8 -- Yes --> S2
    S8 -- No --> S9["Return stateless map"]
```

### 4.3 EMA (`EmaIndicator`)

```mermaid
flowchart TD
    E0["Input: bars, period N, source, initialState"] --> E1{"hasCompleteState(initialState)?"}
    E1 -- Yes --> E2["EmaAccumulator.seeded(N, state.ema)"]
    E1 -- No --> E3["EmaAccumulator.fresh(N)"]
    E2 --> E4["For each bar: val = bar.valueFor(source)"]
    E3 --> E4
    E4 --> E5{"Accumulator seeded?"}
    E5 -- No --> E6["Append val to seedWindow; if size == N, ema = average(seedWindow)"]
    E5 -- Yes --> E7["ema = internal(val * k + ema * (1 - k)), k = 2/(N+1)"]
    E6 --> E8{"Seeded now?"}
    E8 -- No --> E10{"More bars?"}
    E8 -- Yes --> E9["Emit values (value=publish(ema)) and state (ema at scale 12)"]
    E7 --> E9
    E9 --> E10
    E10 -- Yes --> E4
    E10 -- No --> E11["Return stateful points map"]
```

### 4.4 RSI (`RsiIndicator`)

```mermaid
flowchart TD
    R0["Input: bars, period N, source, initialState"] --> R1{"hasCompleteState(avgGain, avgLoss, priceClose)?"}
    R1 -- Yes --> R2["Restore avgGain, avgLoss, previousPrice; seeded = true"]
    R1 -- No --> R3["previousPrice = null; seeded = false; init seedGains/seedLosses"]
    R2 --> R4["For each bar: cur = bar.valueFor(source)"]
    R3 --> R4
    R4 --> R5{"previousPrice == null?"}
    R5 -- Yes --> R6["previousPrice = cur"]
    R5 -- No --> R7["delta = cur - previousPrice; gain = max(delta,0); loss = max(-delta,0)"]
    R7 --> R8{"seeded?"}
    R8 -- No --> R9["Add gain/loss to seed lists; if size == N: avg = average(seed), seeded = true"]
    R8 -- Yes --> R10["Wilder smooth: avg = (avg * (N-1) + curGainOrLoss) / N"]
    R9 --> R11{"seeded now?"}
    R10 --> R11
    R11 -- Yes --> R12{"avgLoss == 0?"}
    R12 -- Yes --> R13["rsi = 100.0000"]
    R12 -- No --> R14["rs = avgGain / avgLoss; rsi = 100 - 100 / (1 + rs)"]
    R13 --> R15["Emit values (value=publish(rsi)) and state (avgGain, avgLoss, priceClose)"]
    R14 --> R15
    R11 -- No --> R16["previousPrice = cur"]
    R15 --> R16
    R6 --> R17{"More bars?"}
    R16 --> R17
    R17 -- Yes --> R4
    R17 -- No --> R18["Return stateful points map"]
```

### 4.5 MACD (`MacdIndicator`)

```mermaid
flowchart TD
    M0["Input: bars, fast F, slow S, signal G, source, initialState"] --> M1{"hasCompleteState(fastEma, slowEma, signalEma)?"}
    M1 -- Yes --> M2["Create 3 seeded EmaAccumulators (fast, slow, signal)"]
    M1 -- No --> M3["Create 3 fresh EmaAccumulators (fast, slow, signal)"]
    M2 --> M4["For each bar: val = bar.valueFor(source)"]
    M3 --> M4
    M4 --> M5["Advance fastAcc.next(val) and slowAcc.next(val)"]
    M5 --> M6{"Both fast and slow present?"}
    M6 -- No --> M11{"More bars?"}
    M6 -- Yes --> M7["macd = internal(fast - slow); advance signalAcc.next(macd)"]
    M7 --> M8{"signal present?"}
    M8 -- Yes --> M9["histogram = macd - signal; emit {macd, signal, histogram} + full 3-key state"]
    M8 -- No --> M10["Emit partial values={macd} + partial state={fastEma, slowEma}"]
    M9 --> M11
    M10 --> M11
    M11 -- Yes --> M4
    M11 -- No --> M12["Return stateful points map"]
```

### 4.6 Stochastic Oscillator (`StochasticIndicator`)

```mermaid
flowchart TD
    K0["Input: bars, k=K, kSmooth=Ks, dSmooth=Ds"] --> K1["Init rolling windows: highs/lows (K), rawK (Ks), slowK (Ds)"]
    K1 --> K2["For each bar: push high, low; evict if size > K"]
    K2 --> K3{"highs.size() == K?"}
    K3 -- No --> K11{"More bars?"}
    K3 -- Yes --> K4["range = max(highs) - min(lows)"]
    K4 --> K5{"range == 0?"}
    K5 -- Yes --> K6["rawK = 0"]
    K5 -- No --> K7["rawK = ((close - lowestLow) / range) * 100"]
    K6 --> K8["Push rawK to rawKWindow (size Ks); update sumRawK"]
    K7 --> K8
    K8 --> K9{"rawKWindow.size() == Ks?"}
    K9 -- No --> K11
    K9 -- Yes --> K10["valueK = sumRawK / Ks; push to kWindow (size Ds); if size == Ds emit {k, d} else emit {k}"]
    K10 --> K11
    K11 -- Yes --> K2
    K11 -- No --> K12["Return stateless map"]
```

### 4.7 Bollinger Bands (`BollingerBandsIndicator`)

```mermaid
flowchart TD
    B0["Input: bars, period N, stdDev m, source"] --> B1["Init ArrayDeque window, sumPrice = 0, sumPriceSq = 0"]
    B1 --> B2["For each bar: val = bar.valueFor(source)"]
    B2 --> B3["Push val; sumPrice += val; sumPriceSq += val * val"]
    B3 --> B4{"window.size() > N?"}
    B4 -- Yes --> B5["Pop oldest; sumPrice -= oldest; sumPriceSq -= oldest^2"]
    B4 -- No --> B6{"window.size() == N?"}
    B5 --> B6
    B6 -- No --> B11{"More bars?"}
    B6 -- Yes --> B7["sma = sumPrice / N; variance = (sumPriceSq / N) - sma^2"]
    B7 --> B8["Clamp variance < 0 to 0; stdDev = sqrt(variance, precision 16)"]
    B8 --> B9["upper = sma + m*stdDev; lower = sma - m*stdDev"]
    B9 --> B10["bandwidth = (sma == 0) ? 0 : (upper - lower) / sma; emit {upper, middle, lower, bandwidth}"]
    B10 --> B11
    B11 -- Yes --> B2
    B11 -- No --> B12["Return stateless map"]
```

---

## 5. Edge Cases & Timeframe Nuances

- **Partial-Key Warm-Up Windows:**
  - `MacdIndicator` emits `macd` (and partial state `{fastEma, slowEma}`) before `signal` / `histogram` are ready; `hasCompleteState` requires all 3 state keys (`fastEma`, `slowEma`, `signalEma`), so partial warm-up rows safely fall back to full history until complete.
  - `StochasticIndicator` emits `k` starting at bar $K + K_s - 1$ and adds `d` starting at bar $K + K_s + D_s - 2$.
- **Division-by-Zero & Precision Guards:**
  - **RSI:** When `avgLoss == 0` (including flat series where both `avgGain == 0` and `avgLoss == 0`), RSI deterministically returns `100.0000`.
  - **Stochastic:** When `highestHigh == lowestLow` (`range == 0`), `rawK` defaults to `0`.
  - **Bollinger Bands:** Floating-point/rounding negative variance (`variance.signum() < 0`) is clamped to `0`; `sqrt` uses `MathContext(16, HALF_UP)` to prevent non-terminating decimal expansion; when `sma == 0`, `bandwidth` returns `0`.
- **JSONB Scale-Insensitive Diffing:** PostgreSQL `jsonb` deserialization can alter trailing zeros (e.g. `12.5` vs `12.5000`). `IndicatorIncrementalPlanner.mapsNumericallyEqual` compares entries via `BigDecimal.compareTo(...) == 0` so unchanged mid-week rows do not trigger unnecessary SQL `UPDATE`s.
- **Weekly Mid-Week Non-Compounding Rule:** Recomputing an in-progress weekly bar (Mon–Fri) always resumes stateful indicators from `previous.state` (week $t - 1$), never from week $t$'s own `latest.state`, preventing recursive double-smoothing across repeated runs in the same week.
- **LazyInitializationException Prevention:** Bulk anchor and tail-bar queries are wrapped in `@Transactional(readOnly = true)` via the `@Autowired @Lazy` self-proxy so `@ManyToOne(LAZY)` foreign key IDs are read cleanly before fanning out into per-ticker `REQUIRES_NEW` transactions.
