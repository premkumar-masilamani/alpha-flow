# Support & Resistance Zone Engine

## 1. Purpose & Role in Pipeline

The Support & Resistance (S&R) stage identifies institutional-grade horizontal supply and demand zones for each active ticker across both timeframes:

- **Step 3 (`CALCULATE_DAILY_SUPPORT_RESISTANCE`):** Computes daily S&R zones from `daily_prices` and persisted confirmed swings in `daily_market_structures`, storing a snapshot keyed by the latest bar's `price_date` in `daily_support_resistances`.
- **Step 9 (`CALCULATE_WEEKLY_SUPPORT_RESISTANCE`):** Computes weekly S&R zones from `weekly_prices` and persisted confirmed swings in `weekly_market_structures`, storing (or refreshing mid-week) a snapshot in `weekly_support_resistances`.

Unlike naïve fixed-grid binning, AlphaFlow implements a **four-stage Dow-ATR pipeline**: Wilder's ATR-14 volatility scaling, Close-confirmed Dow Theory swing pivot extraction, two-pointer price clustering with chronological lifecycle validation (role flips and false-breakout limits), and strict open-interval greedy non-overlapping suppression.

### Upstream & Downstream Dependencies
- **Upstream:** `daily_prices` (Step 1) and `daily_market_structures` (Step 2) for `Timeframe.DAILY`; `weekly_prices` (Step 7) and `weekly_market_structures` (Step 8) for `Timeframe.WEEKLY`.
- **Downstream:** Served directly via `GET /api/tickers/{symbol}/support-resistances?timeframe={DAILY|WEEKLY}&date={YYYY-MM-DD}` (`SupportResistanceController` → `SupportResistanceService`).

---

## 2. Code Grounding & DB Entities

### Source Classes & Helpers
| Component | Fully Qualified Class | Key Methods / Role |
| :--- | :--- | :--- |
| Calculator (`PipelineJob`) | `com.alphaflow.engine.calculators.SupportResistanceCalculator` | `shouldRun`, `execute`, `computeSupportResistancesForTicker`, `computeBuckets`, `buildCandidateZones`, `evaluateZoneLifecycle`, `resolveLevelType`, `applyNonOverlappingSuppression` |
| Swing Source | `DailyMarketStructureRepository` / `WeeklyMarketStructureRepository` | `findSwingsByTickerOrderByPriceDateAsc(ticker)` reading persisted Dow-ATR swings produced by `MarketStructureCalculator` |
| ATR Math Utility | `com.alphaflow.engine.indicators.utils.IndicatorMath` | `calculateTrueRange`, `calculateWilderAtrSeries`, `divide`, `publish` |
| Config Constants | `com.alphaflow.engine.configs.SupportResistanceConfig` & `MarketStructureConfig` | Pure `static final` algorithm thresholds (no `application.properties` overrides) |
| Internal Models & Enums | `Bucket`, `LevelType` (`SUPPORT`, `RESISTANCE`), `SwingPoint`, `SwingType` (`HIGH`, `LOW`) | Intermediate zone & pivot structures |

### Configuration Constants (`SupportResistanceConfig`)
| Constant | Value | Meaning |
| :--- | :--- | :--- |
| `ATR_PERIOD` | `14` | Wilder ATR smoothing period (minimum bars required for swing detection is `ATR_PERIOD + 1 = 15`). |
| `SWING_ATR_MULTIPLIER` | `2.0` | Close reversal threshold (`2.0 * ATR[i]`) required to lock a Dow swing high/low. |
| `ZONE_ATR_MULTIPLIER` | `1.0` | Total zone width $\Delta = 1.0 \times \text{ATR}_{14,\text{latest}}$; half-zone $\Delta_{\text{half}} = 0.5 \times \text{ATR}_{14,\text{latest}}$. |
| `BREACH_ATR_MULTIPLIER` | `1.0` | Decisive breach margin (`1.0 * ATR[i]`) beyond the zone boundary required to trigger a role flip. |
| `MAX_ALLOWED_FLIPS` | `1` | Maximum decisive role reversals (`SUPPORT <-> RESISTANCE`) tolerated before resetting a zone. |
| `MAX_FALSE_BREAKOUTS` | `1` | Maximum mild-breach-and-reclaim whipsaws tolerated before invalidating a zone. |
| `MIN_TOUCH_COUNT` | `2` | Minimum surviving swing touches required for a zone to qualify. |

### Database Entities & Tables
| Entity | Table | Primary Key | Unique Constraint |
| :--- | :--- | :--- | :--- |
| `DailySupportResistance` | `daily_support_resistances` | `daily_support_resistance_id` (`SEQUENCE`, `daily_support_resistances_seq` inc 50) | `uk_daily_support_resistances (ticker_id, price_date, zone_bottom, zone_top)` |
| `WeeklySupportResistance` | `weekly_support_resistances` | `weekly_support_resistance_id` (`SEQUENCE`, `weekly_support_resistances_seq` inc 50) | `uk_weekly_support_resistances (ticker_id, price_date, zone_bottom, zone_top)` |

Columns on both tables: `ticker_id`, `price_date`, `zone_bottom`, `zone_top`, `zone_midpoint` (`NUMERIC(18, 4)`), `touch_count` (`INTEGER`), `first_touch_date` (`DATE`), `last_touch_date` (`DATE`), `level_type` (`VARCHAR(20)`), `created_at` (`TIMESTAMPTZ`).

---

## 3. Mathematical / Algorithmic Logic

All internal arithmetic runs at `INTERNAL_SCALE = 12` (`RoundingMode.HALF_UP`); published zone bounds and midpoints are rounded to `PUBLISHED_SCALE = 4`.

### Stage 1: Wilder's Rolling ATR-14 (`IndicatorMath.calculateWilderAtrSeries`)
For bar $i \in [0, N-1]$:

$$
\text{TR}_i = \begin{cases}
|H_0 - L_0| & \text{if } i = 0 \\
\max\big(|H_i - L_i|,\; |H_i - C_{i-1}|,\; |L_i - C_{i-1}|\big) & \text{if } i > 0
\end{cases}
$$

Indices $0 \dots 12$ emit `null`. The seed at index $13$ and subsequent Wilder values for $i \ge 14$ are:

$$
\text{ATR}_{13} = \frac{1}{14}\sum_{k=0}^{13} \text{TR}_k, \qquad
\text{ATR}_i = \frac{13 \cdot \text{ATR}_{i-1} + \text{TR}_i}{14}
$$

### Stage 2: Close-Confirmed Dow Theory Swing Pivots (`DowAtrSwingDetector`)
Requires $N \ge 15$ bars (`bars.size() > ATR_PERIOD`). Seeded at index `13` with `extremeHigh = H[13]`, `extremeLow = L[13]`, `activeWave = null`. For each bar $i = 14 \dots N-1$ with $\tau_i = 2.0 \times \text{ATR}_i > 0$:
- **Undetermined (`activeWave == null`):** Track both running extremes. If $H_{\text{ext}} - C_i \ge \tau_i$, lock a `SwingType.HIGH` pivot at $H_{\text{ext}}$ and switch to `activeWave = LOW`; else if $C_i - L_{\text{ext}} \ge \tau_i$, lock a `SwingType.LOW` pivot at $L_{\text{ext}}$ and switch to `activeWave = HIGH`.
- **`activeWave == HIGH`:** Extend $H_{\text{ext}}$ on new highs; lock `HIGH` pivot when $H_{\text{ext}} - C_i \ge \tau_i$ and switch to `LOW`.
- **`activeWave == LOW`:** Extend $L_{\text{ext}}$ on new lows; lock `LOW` pivot when $C_i - L_{\text{ext}} \ge \tau_i$ and switch to `HIGH`.

If fewer than `MIN_TOUCH_COUNT` (`2`) swings are detected, `computeBuckets` returns an empty list.

### Stage 3: Zone Sizing, Two-Pointer Clustering & Chronological Lifecycle Validation
Using the latest volatility reading $\text{ATR}_{\text{latest}} = \text{ATR}_{N-1}$:

$$
\Delta = 1.0 \times \text{ATR}_{\text{latest}}, \qquad \Delta_{\text{half}} = \frac{\Delta}{2} = 0.5 \times \text{ATR}_{\text{latest}}
$$

1. **Two-Pointer Candidate Clustering (`buildCandidateZones`):**
   Sort all swings ascending by price. For each anchor swing $s_i$, maintain sliding pointers `[left, right)` covering all swings within $[s_i.\text{price} - \Delta_{\text{half}},\; s_i.\text{price} + \Delta_{\text{half}}]$. Whenever `right - left >= 2` and `(left, right)` differs from the previous window:
   $$
   \mu_0 = \frac{1}{|M|}\sum_{s \in M} s.\text{price}, \qquad
   Z_{\text{bottom},0} = \text{publish}(\mu_0 - \Delta_{\text{half}}), \qquad
   Z_{\text{top},0} = \text{publish}(\mu_0 + \Delta_{\text{half}})
   $$
2. **Chronological Lifecycle Replay (`evaluateZoneLifecycle`):**
   Replay bars chronologically from the earliest member's `barIndex` to $N - 1$ with breach margin $m_i = 1.0 \times \text{ATR}_i$:
   - When bar $i$ is a member swing, add it to `activeMembers` (initializing `activeRole = SUPPORT` for `SwingType.LOW`, `RESISTANCE` for `SwingType.HIGH` when `activeMembers` was empty).
   - While `activeMembers` is non-empty, evaluate $C_i$ against the candidate zone:
     - **Support role:** `isDecisiveBreach` $\iff C_i < Z_{\text{bottom},0} - m_i$; `isMildBreach` $\iff C_i < Z_{\text{bottom},0}$.
     - **Resistance role:** `isDecisiveBreach` $\iff C_i > Z_{\text{top},0} + m_i$; `isMildBreach` $\iff C_i > Z_{\text{top},0}$.
   - **State transitions:**
     - **Decisive breach:** If `flipCount < MAX_ALLOWED_FLIPS` (`< 1`), increment `flipCount`, invert `activeRole` (`SUPPORT <-> RESISTANCE`), and reset `inMildBreach = false`, `falseBreakoutCount = 0`. Otherwise **reset the zone** (`activeMembers.clear()`, `activeRole = null`, counters zeroed).
     - **Mild breach:** Set `inMildBreach = true`.
     - **Reclaim (`!isDecisiveBreach && !isMildBreach && inMildBreach`):** Increment `falseBreakoutCount` and clear `inMildBreach`. Reclaims do **not** award touch credits. If `falseBreakoutCount > MAX_FALSE_BREAKOUTS` (`> 1`), **reset the zone**.
3. **Final Band Reconstruction & Role Resolution (`resolveLevelType`):**
   If `activeMembers.size() >= 2`, recompute the centroid $\mu_f$ from surviving `activeMembers` only, rebuild $[Z_{\text{bottom}}, Z_{\text{top}}] = [\text{publish}(\mu_f - \Delta_{\text{half}}),\; \text{publish}(\mu_f + \Delta_{\text{half}})]$, midpoint $\text{publish}((Z_{\text{bottom}} + Z_{\text{top}}) / 2)$, and resolve the final role against $C_{\text{latest}}$:
   $$
   \text{LevelType} = \begin{cases}
   \text{SUPPORT} & \text{if } C_{\text{latest}} > Z_{\text{top}} \\
   \text{RESISTANCE} & \text{if } C_{\text{latest}} < Z_{\text{bottom}} \\
   \text{activeRole} & \text{if } Z_{\text{bottom}} \le C_{\text{latest}} \le Z_{\text{top}}
   \end{cases}
   $$

### Stage 4: Greedy Non-Overlapping Suppression (`applyNonOverlappingSuppression`)
1. Sort surviving candidate buckets by:
   - `touchCount` **DESC**
   - `lastTouchDate` **DESC**
   - `midpoint` **DESC**
2. Greedily accept a candidate iff it has **zero strict open-interval overlap** with every already-selected zone:
   $$
   \text{overlaps}(A, B) \iff (A.\text{bottom} < B.\text{top}) \land (A.\text{top} > B.\text{bottom})
   $$
   (Zones sharing only an exact boundary $A.\text{bottom} = B.\text{top}$ are permitted.)
3. Return selected zones sorted by `midpoint` **DESC**.

---

## 4. Code-Derived Mermaid Flowchart

```mermaid
flowchart TD
    Start["SupportResistanceCalculator.computeBuckets(bars)"] --> Stage1["Stage 1: IndicatorMath.calculateWilderAtrSeries(bars, 14)"]
    Stage1 --> AtrOk{"bars.size() > 14 AND atrSeries valid?"}
    AtrOk -- No --> Empty["Return empty list"]
    AtrOk -- Yes --> Stage2["Stage 2: DowAtrSwingDetector.detectSwings(bars, atr, 14, 2.0)"]
    Stage2 --> MinSwings{"swings.size() >= MIN_TOUCH_COUNT (2)?"}
    MinSwings -- No --> Empty
    MinSwings -- Yes --> ZoneSize["Compute zoneWidth = 1.0 * latestAtr; halfZone = 0.5 * latestAtr"]
    ZoneSize --> Cluster["Stage 3a: Sort swings by price; two-pointer window [p - halfZone, p + halfZone]"]
    Cluster --> CandidateLoop["For each unique window with memberCount >= 2"]

    subgraph Lifecycle["Stage 3b: evaluateZoneLifecycle() — Chronological Bar Replay"]
        InitZone["Compute initialBottom, initialTop from centroid +/- halfZone"]
        InitZone --> BarLoop["For bar i = earliestMemberIndex .. N-1"]
        BarLoop --> IsMember{"Bar i is a cluster swing?"}
        IsMember -- Yes --> AddTouch["Add to activeMembers; init activeRole if empty"]
        IsMember -- No --> ActiveCheck
        AddTouch --> ActiveCheck{"activeMembers non-empty?"}
        ActiveCheck -- No --> NextBar{"More bars?"}
        ActiveCheck -- Yes --> Margin["breachMargin = 1.0 * ATR[i]; eval decisive vs mild breach"]
        Margin --> Decisive{"isDecisiveBreach?"}
        Decisive -- Yes --> CanFlip{"flipCount < MAX_ALLOWED_FLIPS (1)?"}
        CanFlip -- Yes --> FlipRole["flipCount++; invert SUPPORT <-> RESISTANCE; clear mild breach"]
        CanFlip -- No --> ResetZone["Reset zone: clear activeMembers, role=null, counters=0"]
        Decisive -- No --> Mild{"isMildBreach?"}
        Mild -- Yes --> SetMild["inMildBreach = true"]
        Mild -- No --> Reclaim{"inMildBreach was true?"}
        Reclaim -- Yes --> IncFB["falseBreakoutCount++; inMildBreach = false"]
        IncFB --> ExceedFB{"falseBreakoutCount > MAX_FALSE_BREAKOUTS (1)?"}
        ExceedFB -- Yes --> ResetZone
        ExceedFB -- No --> NextBar
        Reclaim -- No --> NextBar
        FlipRole --> NextBar
        ResetZone --> NextBar
        SetMild --> NextBar
        NextBar -- Yes --> BarLoop
        NextBar -- No --> Survived{"activeMembers.size() >= 2?"}
        Survived -- No --> DropCand["Discard candidate"]
        Survived -- Yes --> FinalBand["Recompute finalBottom/Top/Midpoint; resolveLevelType(latestClose)"]
    end

    CandidateLoop --> InitZone
    FinalBand --> Stage4["Stage 4: applyNonOverlappingSuppression()"]
    DropCand --> Stage4

    subgraph Suppression["Stage 4: Greedy Non-Overlapping Suppression"]
        SortCand["Sort by touchCount DESC, lastTouchDate DESC, midpoint DESC"]
        SortCand --> OverlapCheck{"candidate.bottom < kept.top AND candidate.top > kept.bottom?"}
        OverlapCheck -- Yes --> Suppress["Suppress candidate"]
        OverlapCheck -- No --> Keep["Add to selected"]
        Keep --> FinalSort["Sort selected zones by midpoint DESC"]
    end

    Stage4 --> SortCand
    FinalSort --> Persist["Persist to daily_support_resistances / weekly_support_resistances"]
```

---

## 5. Edge Cases & Timeframe Nuances

- **Insufficient History:** Fewer than `ATR_PERIOD + 1 = 15` bars yields an empty swing list and persists zero zones without throwing an exception.
- **Zero-Volatility / Flat ATR:** `DowAtrSwingDetector` skips reversal checks whenever `reversalThreshold = 2.0 * ATR[i] <= 0`, preventing spurious pivots on zero-range price series.
- **Zone Inside Latest Close:** When `finalBottom <= latestClose <= finalTop`, `resolveLevelType` preserves the chronologically evolved `activeRole` rather than forcing a flip mid-zone.
- **Daily vs. Weekly Gating & Mid-Week Idempotency:**
  - **`Timeframe.DAILY`:** `shouldRun` runs `hasPendingDailySupportResistance()`, and `execute` fetches only pending tickers (`findTickersWithPendingDailySupportResistance()`), appending a new snapshot for `bars.getLast().date()`.
  - **`Timeframe.WEEKLY`:** `shouldRun` returns `true` if any active ticker is behind or if today (UTC) is a trading weekday (`Mon–Fri`) and `MAX(wp.priceDate) == currentWeekMonday`. Inside `computeSupportResistancesForTicker` (`REQUIRES_NEW`), if `latestCalculatedDate != null && !latestCalculatedDate.isBefore(priceDate)`, the calculator executes an atomic `@Modifying(flushAutomatically = true)` `deleteByTickerAndPriceDate(ticker, priceDate)` before `saveAll(...)` so repeated same-week runs never violate `uk_weekly_support_resistances`.
- **Unsupported Timeframe:** Passing `null` or an unrecognized `Timeframe` logs an error and throws `IllegalArgumentException("Unsupported timeframe: " + timeframe)`.
