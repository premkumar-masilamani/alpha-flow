# Chart Pattern & Pivot Detection Engine

## 1. Purpose & Role in Pipeline

The Chart Pattern stage extracts structural market geometry from OHLCV price series using Close-confirmed Dow Theory swing pivots, classifies the prior trend, detects **12 classical multi-pivot chart patterns** (8 reversals and 4 continuations), evaluates breakout/target/invalidation status across subsequent price bars, and persists dated snapshots with rolling retention:

- **Step 6 (`CALCULATE_DAILY_CHART_PATTERN`):** Computes daily chart patterns from `daily_prices` and persisted swings/trends in `daily_market_structures` into `daily_chart_patterns` (retaining 30 days of snapshots).
- **Step 12 (`CALCULATE_WEEKLY_CHART_PATTERN`):** Computes (or refreshes mid-week) weekly chart patterns from `weekly_prices` and persisted swings/trends in `weekly_market_structures` into `weekly_chart_patterns` (retaining 84 days / 12 weeks of snapshots).

### Upstream & Downstream Dependencies
- **Upstream:** `daily_prices` (Step 1) and `daily_market_structures` (Step 2) for `Timeframe.DAILY`; `weekly_prices` (Step 7) and `weekly_market_structures` (Step 8) for `Timeframe.WEEKLY`.
- **Downstream:** Served via `GET /api/tickers/{symbol}/chart-patterns?timeframe={DAILY|WEEKLY}&date={YYYY-MM-DD}&statuses=...&page=0&size=250` (`ChartPatternController` → `ChartPatternService`, defaulting `statuses` to `[IN_PROGRESS, COMPLETED]` and clamping `size` to `[1, 1000]` via `PaginationConstants`).

---

## 2. Code Grounding & DB Entities

### Source Classes & Helpers
| Component | Fully Qualified Class | Role |
| :--- | :--- | :--- |
| Calculator (`PipelineJob`) | `com.alphaflow.engine.calculators.ChartPatternCalculator` | `shouldRun`, `execute`, `computeChartPatternsForTicker` (`REQUIRES_NEW` via self-proxy), `detectPatternsFromSwings`, `evaluateStatusAndBreakout` |
| Swings & Prior Trends | `DailyMarketStructureRepository` / `WeeklyMarketStructureRepository` | `findSwingsByTickerOrderByPriceDateAsc(ticker)` reading persisted Dow-ATR swings and point-in-time `DowTrend` produced by `MarketStructureCalculator` |
| Config Constants | `com.alphaflow.engine.configs.ChartPatternConfig` & `MarketStructureConfig` | Pure `static final` tolerances, depth ratios, and retention windows (no `application.properties` keys) |
| Enums & Models | `ChartPatternType` (12 values), `ChartPatternStatus` (4 values), `ChartPatternPivot` (JSONB POJO), `SwingPoint`, `SwingType`, `DowTrend` | Pattern types, lifecycle states, and pivot serialization |

### Configuration Constants (`ChartPatternConfig`)
| Constant | Value | Usage |
| :--- | :--- | :--- |
| `ATR_PERIOD` / `MIN_BARS` | `14` / `15` | Wilder ATR period and minimum bars required to run detection. |
| `SWING_ATR_MULTIPLIER` | `2.0` | Reversal threshold (`2.0 * ATR[i]`) for `DowAtrSwingDetector`. |
| `TOLERANCE_3_PERCENT` | `0.035` (3.5%) | Double Top/Bottom peak/trough alignment & Ascending/Descending Triangle flat boundaries. |
| `TOLERANCE_4_PERCENT` | `0.040` (4.0%) | Triple Top/Bottom peak/trough spread & Cup & Handle rim alignment. |
| `TOLERANCE_5_PERCENT` | `0.050` (5.0%) | Head & Shoulders / Inverse H&S left-vs-right shoulder symmetry. |
| `MIN_DEPTH_RATIO` | `0.015` (1.5%) | Minimum relative height/depth for Double & Triple Tops/Bottoms. |
| `CUP_MIN_DEPTH_RATIO` | `0.04` (4.0%) | Minimum cup depth relative to left rim (`p1`) for Cup & Handle. |
| `DAILY_RETENTION_DAYS` / `WEEKLY_RETENTION_DAYS` | `30` / `84` | Rolling snapshot purge window per timeframe. |

### Database Entities & Tables
| Entity | Table | Primary Key | Unique Constraint & Index |
| :--- | :--- | :--- | :--- |
| `DailyChartPattern` | `daily_chart_patterns` | `daily_chart_pattern_id` (`SEQUENCE`) | `(ticker_id, price_date, pattern_type, start_date)`, index `(ticker_id, price_date, status, end_date DESC)` |
| `WeeklyChartPattern` | `weekly_chart_patterns` | `weekly_chart_pattern_id` (`SEQUENCE`) | Same schema & constraints |

Columns: `ticker_id`, `price_date` (snapshot date = `bars.getLast().date()`), `pattern_type`, `sentiment`, `status`, `start_date`, `end_date`, `breakout_date`, `neckline_slope` (currently `null`), `neckline_price`, `target_price`, `stop_loss_price`, `invalidation_price` (`NUMERIC(18, 4)`), `pivot_points` (`JSONB` array of `ChartPatternPivot(date, price, type, role)`).

---

## 3. Mathematical / Algorithmic Logic

### 3.1 Wilder ATR-14 & Dow-ATR Swing Pivot State Machine
1. Computes `atrSeries = IndicatorMath.calculateWilderAtrSeries(bars, 14)` (seed at index `13`; Wilder smoothing $\text{ATR}_i = (13 \cdot \text{ATR}_{i-1} + \text{TR}_i) / 14$ at scale 12).
2. `DowAtrSwingDetector.detectSwings` seeds `extremeHigh = H[13]`, `extremeLow = L[13]`, `activeWave = null`, and scans $i = 14 \dots N-1$ with $\tau_i = 2.0 \times \text{ATR}_i > 0$:
   - Locks a `SwingType.HIGH` pivot when $H_{\text{ext}} - C_i \ge \tau_i$ and switches to `activeWave = LOW`.
   - Locks a `SwingType.LOW` pivot when $C_i - L_{\text{ext}} \ge \tau_i$ and switches to `activeWave = HIGH`.
   - Produces a strictly alternating zigzag sequence of `SwingPoint`s. Requires `swings.size() >= MIN_PIVOTS_FOR_PATTERNS` (`3`).

### 3.2 Prior Trend Classification (`DowTrendClassifier`)
For any pattern starting at swing index $k$, `classifyPriorTrend(swings, k)` inspects the 4 immediately preceding swings `swings[k-4 .. k-1]` (extracting `(earlierHigh, laterHigh)` and `(earlierLow, laterLow)`):

$$
\text{DowTrend} = \begin{cases}
\text{UPTREND} & \text{if } H_{\text{later}} > H_{\text{earlier}} \land L_{\text{later}} > L_{\text{earlier}} \\
\text{DOWNTREND} & \text{if } H_{\text{later}} < H_{\text{earlier}} \land L_{\text{later}} < L_{\text{earlier}} \\
\text{SIDEWAYS} & \text{otherwise (including } k < 4\text{)}
\end{cases}
$$

### 3.3 All 12 `ChartPatternType` Detection Rules
All prices are scaled to `PRICE_SCALE = 4` (`RoundingMode.HALF_UP`) using `MATH_CONTEXT = MathContext(18, HALF_UP)`.

| `ChartPatternType` | Sentiment | Pivots (Start) | Prior Trend | Structural Rules | Trigger (Neckline) / Target / Stop / Invalidation |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `DOUBLE_TOP` | `BEARISH_REVERSAL` | 3 (`HIGH`) | `UPTREND` | $\frac{\lvert p_1 - p_3 \rvert}{\max(p_1,p_3)} \le 0.035$; $\frac{\max(p_1,p_3) - p_2}{\max(p_1,p_3)} \ge 0.015$ | Trigger $p_2$, Target $p_2 - d$, Stop $p_3$, Inval $\max(p_1,p_3)$ |
| `DOUBLE_BOTTOM` | `BULLISH_REVERSAL` | 3 (`LOW`) | `DOWNTREND` | $\frac{\lvert p_1 - p_3 \rvert}{\max(p_1,p_3)} \le 0.035$; $\frac{p_2 - \min(p_1,p_3)}{p_2} \ge 0.015$ | Trigger $p_2$, Target $p_2 + h$, Stop $p_3$, Inval $\min(p_1,p_3)$ |
| `TRIPLE_TOP` | `BEARISH_REVERSAL` | 5 (`HIGH`) | `UPTREND` | $\frac{\max(p_1,p_3,p_5) - \min(p_1,p_3,p_5)}{\max(p_1,p_3,p_5)} \le 0.040$; $\frac{\max - \min(p_2,p_4)}{\max} \ge 0.015$ | Trigger $\min(p_2,p_4)$, Target $\text{trig} - h$, Stop $p_5$, Inval $\max(p_1,p_3,p_5)$ |
| `TRIPLE_BOTTOM` | `BULLISH_REVERSAL` | 5 (`LOW`) | `DOWNTREND` | $\frac{\max(p_1,p_3,p_5) - \min(p_1,p_3,p_5)}{\max(p_1,p_3,p_5)} \le 0.040$; $\frac{\max(p_2,p_4) - \min}{\max(p_2,p_4)} \ge 0.015$ | Trigger $\max(p_2,p_4)$, Target $\text{trig} + h$, Stop $p_5$, Inval $\min(p_1,p_3,p_5)$ |
| `HEAD_AND_SHOULDERS` | `BEARISH_REVERSAL` | 5 (`HIGH`) | `UPTREND` | $p_3 > p_1 \land p_3 > p_5$; $\frac{\lvert p_1 - p_5 \rvert}{\max(p_1,p_5)} \le 0.050$ | Trigger $\min(p_2,p_4)$, Target $\text{trig} - (p_3 - \text{trig})$, Stop $p_5$, Inval $p_3$ |
| `INVERSE_HEAD_AND_SHOULDERS` | `BULLISH_REVERSAL` | 5 (`LOW`) | `DOWNTREND` | $p_3 < p_1 \land p_3 < p_5$; $\frac{\lvert p_1 - p_5 \rvert}{\max(p_1,p_5)} \le 0.050$ | Trigger $\max(p_2,p_4)$, Target $\text{trig} + (\text{trig} - p_3)$, Stop $p_5$, Inval $p_3$ |
| `RISING_WEDGE` | `BEARISH_REVERSAL` | 4 (`LOW`) | Any | $p_4 > p_2 \land p_3 > p_1 \land (p_3 - p_1) > (p_4 - p_2)$ | Trigger $p_3$, Target $p_1$, Stop $p_4$, Inval $p_4$ |
| `FALLING_WEDGE` | `BULLISH_REVERSAL` | 4 (`HIGH`) | Any | $p_3 < p_1 \land p_4 < p_2 \land (p_1 - p_3) > (p_2 - p_4)$ | Trigger $p_3$, Target $p_1$, Stop $p_4$, Inval $p_4$ |
| `ASCENDING_TRIANGLE` | `BULLISH_CONTINUATION` | 4 (`HIGH`) | Any | $\frac{\lvert p_1 - p_3 \rvert}{\max(p_1,p_3)} \le 0.035 \land p_4 > p_2$ | Trigger $\max(p_1,p_3)$, Target $\text{trig} + (\text{trig} - p_2)$, Stop $p_4$, Inval $p_2$ |
| `DESCENDING_TRIANGLE` | `BEARISH_CONTINUATION` | 4 (`LOW`) | Any | $\frac{\lvert p_1 - p_3 \rvert}{\max(p_1,p_3)} \le 0.035 \land p_4 < p_2$ | Trigger $\min(p_1,p_3)$, Target $\text{trig} - (p_2 - \text{trig})$, Stop $p_4$, Inval $p_2$ |
| `SYMMETRICAL_TRIANGLE` | `BULLISH_CONTINUATION` | 4 (`HIGH`) | Any | $p_3 < p_1 \land p_4 > p_2$ | Trigger $p_3$, Target $p_3 + (p_1 - p_2)$, Stop $p_4$, Inval $p_2$ |
| `CUP_AND_HANDLE` | `BULLISH_CONTINUATION` | 4 (`HIGH`) | Any | $\frac{\lvert p_1 - p_3 \rvert}{\max(p_1,p_3)} \le 0.040$; $\frac{\max(p_1,p_3) - p_2}{p_1} \ge 0.04$; $p_4 > p_2$; $(p_3 - p_4) \le \frac{\text{cupDepth}}{2}$ | Trigger $p_3$, Target $p_3 + \text{cupDepth}$, Stop $p_4$, Inval $p_4$ |

### 3.4 Breakout & Lifecycle Status Evaluation (`evaluateStatusAndBreakout`)
Scans every bar strictly after the last pivot (`lastPivotIndex + 1 .. N - 1`):
- **Bullish (`isBullish = true`):**
  - Pre-breakout: `close > trigger` → `brokenOut = true`, record `breakoutDate`; else if `close < invalidation` → `INVALIDATED` (`breakoutDate = null`).
  - Post-breakout (evaluated on the same bar if breakout just occurred): `high >= target` → `TARGET_REACHED`; `close < invalidation` → `INVALIDATED`.
- **Bearish (`isBullish = false`):**
  - Pre-breakout: `close < trigger` → `brokenOut = true`, record `breakoutDate`; else if `close > invalidation` → `INVALIDATED` (`breakoutDate = null`).
  - Post-breakout: `low <= target` → `TARGET_REACHED`; `close > invalidation` → `INVALIDATED`.
- End of bars: returns `COMPLETED` if `brokenOut`, else `IN_PROGRESS`.

---

## 4. Code-Derived Mermaid Flowchart

### 4.1 Pivot Detection, Pattern Scanning & Retention Flow

```mermaid
flowchart TD
    Start["Step 5 (DAILY) / Step 10 (WEEKLY): ChartPatternCalculator"] --> Gate{"shouldRun(timeframe)?"}
    Gate -- No --> Skip["Skip step"]
    Gate -- Yes --> LoadBars["Load full OHLCV bars ASC per ticker (REQUIRES_NEW)"]
    LoadBars --> MinBars{"bars.size() >= MIN_BARS (15)?"}
    MinBars -- No --> NextTicker["Skip ticker (insufficient bars)"]
    MinBars -- Yes --> ATR["Calculate Wilder ATR-14 series"]
    ATR --> Swings["DowAtrSwingDetector.detectSwings(bars, atr, 14, 2.0)"]
    Swings --> MinPiv{"swings.size() >= 3?"}
    MinPiv -- No --> Purge["Purge snapshots older than retentionDays (30d / 84d)"]
    MinPiv -- Yes --> ScanLoop["For each swing index i = 0 .. swings.size() - 3"]
    ScanLoop --> Trend["DowTrendClassifier.classifyPriorTrend(swings, i) over swings[i-4..i-1]"]
    Trend --> Match3["3-pivot checks: DOUBLE_TOP (UPTREND), DOUBLE_BOTTOM (DOWNTREND)"]
    Match3 --> Match4["4-pivot checks: Triangles, Wedges, CUP_AND_HANDLE"]
    Match4 --> Match5["5-pivot checks: TRIPLE_TOP/BOTTOM, HEAD_AND_SHOULDERS / INVERSE"]
    Match5 --> Eval["evaluateStatusAndBreakout() on bars[lastPivotIndex+1 .. N-1]"]
    Eval --> Purge
    Purge --> WeeklyDel{"WEEKLY and latestCalculatedDate >= priceDate?"}
    WeeklyDel -- Yes --> DelW["deleteByTickerAndPriceDate(ticker, priceDate)"]
    WeeklyDel -- No --> Save["saveAll(matches) for snapshot priceDate"]
    DelW --> Save
```

### 4.2 Breakout & Lifecycle Status State Machine (`ChartPatternStatus`)

```mermaid
flowchart TD
    Init["Pattern Detected at lastPivotIndex"] --> Loop{"Next bar exists (i = lastPivotIndex+1 .. N-1)?"}
    Loop -- No --> InProg["Status: IN_PROGRESS (breakoutDate = null)"]
    Loop -- Yes --> CheckBO{"Already brokenOut?"}
    CheckBO -- No --> Trig{"Bullish: close > trigger? / Bearish: close < trigger?"}
    Trig -- Yes --> MarkBO["brokenOut = true; breakoutDate = bar.date"]
    Trig -- No --> PreInval{"Bullish: close < invalidation? / Bearish: close > invalidation?"}
    PreInval -- Yes --> InvalPre["Status: INVALIDATED (breakoutDate = null)"]
    PreInval -- No --> Loop
    MarkBO --> PostCheck
    CheckBO -- Yes --> PostCheck{"Bullish: high >= target? / Bearish: low <= target?"}
    PostCheck -- Yes --> TargetHit["Status: TARGET_REACHED (breakoutDate)"]
    PostCheck -- No --> PostInval{"Bullish: close < invalidation? / Bearish: close > invalidation?"}
    PostInval -- Yes --> InvalPost["Status: INVALIDATED (breakoutDate)"]
    PostInval -- No --> MoreAfter{"More bars?"}
    MoreAfter -- Yes --> Loop
    MoreAfter -- No --> Comp["Status: COMPLETED (breakoutDate)"]
```

---

## 5. Edge Cases & Timeframe Nuances

- **12 Pattern Types in Codebase:** `ChartPatternType` currently defines **12** patterns (8 reversals and 4 continuations). `neckline_slope` exists on the entity/table schema for forward compatibility but is currently stored as `null` in `buildMatch`.
- **Same-Bar Breakout & Target Hit:** When a breakout bar closes beyond `triggerPrice` and its intrabar `high` (bullish) or `low` (bearish) also reaches `targetPrice` on that exact bar, `evaluateStatusAndBreakout` immediately transitions to `TARGET_REACHED` on that bar.
- **Overlapping 4-Pivot Classifications:** Because `ASCENDING_TRIANGLE` and `SYMMETRICAL_TRIANGLE` are evaluated independently on `HIGH`-starting 4-pivot windows, a window with `p3 < p1` within `3.5%` and `p4 > p2` can match both patterns simultaneously (distinct by `pattern_type` in the unique constraint `(ticker_id, price_date, pattern_type, start_date)`).
- **Insufficient Prior Swings for Trend:** When `patternStartIndex < 4`, `DowTrendClassifier` returns `DowTrend.SIDEWAYS`, which naturally suppresses trend-gated reversals (`DOUBLE_TOP/BOTTOM`, `TRIPLE_TOP/BOTTOM`, `HEAD_AND_SHOULDERS`, `INVERSE_HEAD_AND_SHOULDERS`) while still allowing triangles, wedges, and cup & handle formations.
- **Snapshot Retention & Weekly Mid-Week Refresh:** Every run purges historical snapshots older than `30` days (`Timeframe.DAILY`) or `84` days (`Timeframe.WEEKLY`). For `Timeframe.WEEKLY`, if a snapshot for the current Monday `priceDate` already exists, `deleteByTickerAndPriceDate` removes it before inserting the updated snapshot so mid-week reruns remain idempotent.
