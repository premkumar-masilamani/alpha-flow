# Candlestick Pattern Recognition Engine

## 1. Purpose & Role in Pipeline

The Candlestick Pattern stage scans historical OHLC price bars across a 5-bar sliding window to detect **70 classical Japanese candlestick formations** categorized into 4 directional sentiment families (`BULLISH_REVERSAL`, `BEARISH_REVERSAL`, `BULLISH_CONTINUATION`, `BEARISH_CONTINUATION`):

- **Step 3 (`CALCULATE_DAILY_CANDLESTICK_PATTERN`):** Incrementally scans strictly new daily bars (`startIndex = max(4, lastIndex + 1)`) and appends matches to `daily_candlestick_patterns`.
- **Step 8 (`CALCULATE_WEEKLY_CANDLESTICK_PATTERN`):** Re-evaluates from `startIndex = max(4, lastIndex)` (1-week refresh for in-progress weekly candles) and atomically replaces patterns from that week onward in `weekly_candlestick_patterns`.

### Upstream & Downstream Dependencies
- **Upstream:** `daily_prices` (Step 1) for `Timeframe.DAILY`; `weekly_prices` (Step 6) for `Timeframe.WEEKLY`.
- **Downstream:** Served via `GET /api/tickers/{symbol}/candlestick-patterns?timeframe={DAILY|WEEKLY}&page=0&size=250` (clamped `[1, 1000]` via `PaginationConstants`) through `CandlestickPatternController` → `CandlestickPatternService`.

---

## 2. Code Grounding & DB Entities

### Source Classes & Helpers
| Component | Fully Qualified Class | Role |
| :--- | :--- | :--- |
| Calculator (`PipelineJob`) | `com.alphaflow.engine.calculators.CandlestickPatternCalculator` | `shouldRun`, `execute`, `computeCandleStickPatternsForTicker` (`REQUIRES_NEW` via `@Lazy` self-proxy), `findMatches`, `matchesPattern` (all 70 rules) |
| Body SMA Helper | `com.alphaflow.engine.indicators.utils.IndicatorMath` | `computeSimpleMovingAverage(bars, this::body, 14, startIndex)` |
| Match Record | `com.alphaflow.engine.calculators.dtos.PatternMatch` | `record PatternMatch(LocalDate date, CandlestickPattern pattern)` |
| Enums | `com.alphaflow.persistence.enums.CandlestickPattern`, `PatternSentiment` | 70 pattern definitions (`shortName`, `longName`, `sentiment`) across 4 sentiment families |

### Database Entities & Tables
| Entity | Table | Primary Key | Unique Constraint & Index |
| :--- | :--- | :--- | :--- |
| `DailyCandlestickPattern` | `daily_candlestick_patterns` | `daily_candlestick_pattern_id` (`SEQUENCE`) | `uk_daily_candlestick_patterns (ticker_id, price_date, pattern_name)`, `idx_daily_patterns_lookup (ticker_id, price_date DESC)` |
| `WeeklyCandlestickPattern` | `weekly_candlestick_patterns` | `weekly_candlestick_pattern_id` (`SEQUENCE`) | `uk_weekly_candlestick_patterns (ticker_id, price_date, pattern_name)`, `idx_weekly_patterns_lookup (ticker_id, price_date DESC)` |

No `application.properties` keys exist for candlestick patterns; all thresholds are `static final` constants in `CandlestickPatternCalculator`.

---

## 3. Mathematical / Algorithmic Logic

### 3.1 Candle Geometry Primitives & Rolling Body SMA
All geometric calculations use `MathContext(18, RoundingMode.HALF_UP)`. For any bar $x$:

$$
B(x) = |C_x - O_x|, \qquad
U(x) = H_x - \max(O_x, C_x), \qquad
L(x) = \min(O_x, C_x) - L_x
$$

$$
G(x) \iff C_x > O_x \text{ (green/white)}, \qquad
R(x) \iff C_x < O_x \text{ (red/black)}, \qquad
\text{mid}(x) = \frac{O_x + C_x}{2}
$$

Rather than using a prior price-trend filter, relative body size is normalized against a **14-bar rolling SMA of real bodies** (`PERIOD_BODY_SMA = 14`) computed only for the tail slice $[i_{\text{start}}, N-1]$:

$$
A_i = \frac{1}{\min(i + 1, 14)} \sum_{k=\max(0, i - 13)}^{i} B(\text{bar}_k) \quad (\text{scale } 12, \text{ HALF\_UP})
$$

### 3.2 Threshold Constants
| Constant | Value | Usage |
| :--- | :--- | :--- |
| `MIN_BARS` / `LOOKBACK_BARS` | `5` / `4` | Minimum bar count and 5-bar sliding window (`cur = i`, `p1 = i-1`, `p2 = i-2`, `p3 = i-3`, `p4 = i-4`). |
| `THRESHOLD_LARGE` | `1.5` | Long single-bar body (`>= 1.5 * A`). |
| `RATIO_STAR_OUTER` | `0.7` | Outer bars of Morning / Evening Star (`>= 0.7 * A`). |
| `THRESHOLD_HALF` | `0.5` | Medium body / shadow ratio (`0.5`). |
| `THRESHOLD_SMALL` | `0.3` | Small body (`<= 0.3 * A`) or soldier/crow minimum body (`>= 0.3 * A`). |
| `THRESHOLD_VERY_SMALL` | `0.2` | Tiny confirmation body (`Three Stars in the South`). |
| `THRESHOLD_DOJI` / `THRESHOLD_MINIMAL` / `RATIO_HAMMER_UPPER` | `0.1` | Doji body (`<= 0.1 * A`), minimal shadow (`<= 0.1 * B`), near-open alignment. |
| `THRESHOLD_TINY` | `0.05` | Shaven/marubozu shadow (`<= 0.05 * B`) and equal-close / equal-open tolerance (`<= 0.05 * A`). |
| `RATIO_HAMMER_SHADOW` | `2.0` | Long reversal shadow (`>= 2.0 * B`). |

### 3.3 Complete 70-Pattern Catalog by Sentiment Family

Notation: $c = \text{bar}_i$, $p_1 = \text{bar}_{i-1}$, $p_2 = \text{bar}_{i-2}$, $p_3 = \text{bar}_{i-3}$, $p_4 = \text{bar}_{i-4}$, $A = A_i$.

#### A. `BULLISH_REVERSAL` (27 Patterns)
| Enum Name | Bars | Exact Code Condition |
| :--- | :---: | :--- |
| `LONG_WHITE_BODY` | 1 | $G(c) \land B(c) \ge 1.5A$ |
| `BULLISH_MARUBOZU` | 1 | $G(c) \land B(c) \ge A \land U(c) \le 0.05B(c) \land L(c) \le 0.05B(c)$ |
| `HAMMER` | 1 | $B(c) \le 0.3A \land L(c) \ge 2.0B(c) \land U(c) \le 0.1B(c)$ |
| `INVERTED_HAMMER` | 1 | $B(c) \le 0.3A \land U(c) \ge 2.0B(c) \land L(c) \le 0.1B(c)$ |
| `BULLISH_BELT_HOLD` | 1 | $G(c) \land L(c) \le 0.05B(c) \land U(c) \le 0.1B(c) \land B(c) \ge A$ |
| `BULLISH_ENGULFING` | 2 | $R(p_1) \land G(c) \land c.O \le p_1.C \land c.C \ge p_1.O \land (c.O < p_1.C \lor c.C > p_1.O)$ |
| `BULLISH_HARAMI` | 2 | $R(p_1) \land B(p_1) \ge A \land G(c) \land B(c) < B(p_1) \land c.O \ge p_1.C \land c.C \le p_1.O$ |
| `BULLISH_HARAMI_CROSS` | 2 | $R(p_1) \land B(p_1) \ge A \land B(c) \le 0.1A \land c.O \ge p_1.C \land c.C \le p_1.O$ |
| `PIERCING_LINE` | 2 | $R(p_1) \land G(c) \land B(p_1) \ge A \land c.O < p_1.L \land c.C > \text{mid}(p_1) \land c.C \le p_1.O$ |
| `BULLISH_DOJI_STAR` | 2 | $R(p_1) \land B(p_1) \ge A \land B(c) \le 0.1A \land c.O < p_1.C \land c.C < p_1.C$ |
| `BULLISH_MEETING_LINES` | 2 | $R(p_1) \land G(c) \land B(p_1) \ge A \land B(c) \ge A \land c.O < p_1.L \land \lvert c.C - p_1.C \rvert \le 0.05A$ |
| `BULLISH_KICKING` | 2 | $R(p_1), G(c), B \ge A, L,U \le 0.05B$ (both marubozu) $\land c.O > p_1.O$ |
| `HOMING_PIGEON` | 2 | $R(p_1) \land R(c) \land B(p_1) \ge A \land c.O < p_1.O \land c.C > p_1.C$ |
| `MATCHING_LOW` | 2 | $R(p_1) \land R(c) \land \lvert c.C - p_1.C \rvert \le 0.05A$ |
| `THREE_WHITE_SOLDIERS` | 3 | $G(c,p_1,p_2) \land B \ge 0.3A$ each $\land p_1.O < c.O < p_1.C \land p_2.O < p_1.O < p_2.C \land c.C > p_1.C > p_2.C$ |
| `MORNING_STAR` | 3 | $R(p_2) \land B(p_2) \ge 0.7A \land B(p_1) \le 0.3A \land \max(p_1.O,p_1.C) < p_2.C \land G(c) \land B(c) \ge 0.7A \land c.C > \text{mid}(p_2)$ |
| `MORNING_DOJI_STAR` | 3 | Same as `MORNING_STAR` with $B(p_1) \le 0.1A$ |
| `BULLISH_ABANDONED_BABY` | 3 | $R(p_2) \land G(c) \land B(p_1) \le 0.1A \land p_1.H < p_2.L \land p_1.H < c.L$ |
| `BULLISH_TRI_STAR` | 3 | $B(c,p_1,p_2) \le 0.1A \land p_1.O < p_2.C \land p_1.O < c.O$ |
| `THREE_INSIDE_UP` | 3 | $R(p_2) \land B(p_2) \ge A \land G(p_1) \land B(p_1) < B(p_2) \land p_1.O \ge p_2.C \land p_1.C \le p_2.O \land G(c) \land c.C > p_1.H$ |
| `THREE_OUTSIDE_UP` | 3 | $R(p_2) \land G(p_1) \land p_1.O \le p_2.C \land p_1.C \ge p_2.O \land G(c) \land c.C > p_1.C$ |
| `UNIQUE_THREE_RIVERS_BOTTOM` | 3 | $R(p_2) \land B(p_2) \ge A \land R(p_1) \land p_1.C > p_2.C \land p_1.L < p_2.L \land L(p_1) \ge B(p_1) \land G(c) \land B(c) \le 0.5A \land c.L > p_1.L \land c.C \le p_1.O$ |
| `THREE_STARS_IN_SOUTH` | 3 | $R(p_2,p_1,c) \land B(p_2) \ge A \land L(p_2) \ge 0.5B(p_2) \land B(p_1) < B(p_2) \land p_1.L > p_2.L \land L(p_1) \ge 0.5B(p_1) \land B(c) \le 0.2A \land L(c),U(c) \le 0.1B(c)$ |
| `BULLISH_STICK_SANDWICH` | 3 | $R(p_2) \land G(p_1) \land R(c) \land \lvert c.C - p_2.C \rvert \le 0.05A$ |
| `CONCEALING_SWALLOW` | 4 | $R(p_3,p_2,p_1,c) \land B(p_3),B(p_2) \ge A \land L(p_3),U(p_3) \le 0.1B(p_3) \land p_1.O < p_2.C \land U(p_1) \ge 0.5B(p_1) \land c.O > p_1.H \land c.C < p_1.L$ |
| `BULLISH_BREAKAWAY` | 5 | $R(p_4) \land B(p_4) \ge A \land R(p_3,p_2,p_1) \land p_3.H < p_4.L \land p_1.C < p_2.C < p_3.C \land G(c) \land B(c) \ge A \land p_3.O < c.C < p_4.L$ |
| `LADDER_BOTTOM` | 5 | $R(p_4,p_3,p_2,p_1) \land p_2.C < p_3.C < p_4.C \land U(p_1) \ge B(p_1) \land G(c) \land c.O > p_1.O$ |

#### B. `BEARISH_REVERSAL` (27 Patterns)
| Enum Name | Bars | Exact Code Condition |
| :--- | :---: | :--- |
| `LONG_BLACK_BODY` | 1 | $R(c) \land B(c) \ge 1.5A$ |
| `BEARISH_MARUBOZU` | 1 | $R(c) \land B(c) \ge A \land U(c) \le 0.05B(c) \land L(c) \le 0.05B(c)$ |
| `SHOOTING_STAR` | 1 | $B(c) \le 0.3A \land U(c) \ge 2.0B(c) \land L(c) \le 0.1B(c)$ |
| `BEARISH_BELT_HOLD` | 1 | $R(c) \land U(c) \le 0.05B(c) \land L(c) \le 0.1B(c) \land B(c) \ge A$ |
| `HANGING_MAN` | 2 | $B(p_1) \le 0.3A \land L(p_1) \ge 2.0B(p_1) \land U(p_1) \le 0.1B(p_1) \land R(c)$ |
| `BEARISH_ENGULFING` | 2 | $G(p_1) \land R(c) \land c.O \ge p_1.C \land c.C \le p_1.O \land (c.O > p_1.C \lor c.C < p_1.O)$ |
| `BEARISH_HARAMI` | 2 | $G(p_1) \land B(p_1) \ge A \land R(c) \land B(c) < B(p_1) \land c.O \le p_1.C \land c.C \ge p_1.O$ |
| `BEARISH_HARAMI_CROSS` | 2 | $G(p_1) \land B(p_1) \ge A \land B(c) \le 0.1A \land c.O \le p_1.C \land c.C \ge p_1.O$ |
| `DARK_CLOUD_COVER` | 2 | $G(p_1) \land R(c) \land B(p_1) \ge A \land c.O > p_1.H \land c.C < \text{mid}(p_1) \land c.C \ge p_1.O$ |
| `BEARISH_DOJI_STAR` | 2 | $G(p_1) \land B(p_1) \ge A \land B(c) \le 0.1A \land c.O > p_1.C \land c.C > p_1.C$ |
| `BEARISH_MEETING_LINES` | 2 | $G(p_1) \land R(c) \land B(p_1) \ge A \land B(c) \ge A \land c.O > p_1.H \land \lvert c.C - p_1.C \rvert \le 0.05A$ |
| `BEARISH_KICKING` | 2 | $G(p_1), R(c), B \ge A, L,U \le 0.05B$ (both marubozu) $\land c.O < p_1.O$ |
| `MATCHING_HIGH` | 2 | $G(p_1) \land G(c) \land \lvert c.C - p_1.C \rvert \le 0.05A$ |
| `THREE_BLACK_CROWS` | 3 | $R(c,p_1,p_2) \land B \ge 0.3A$ each $\land p_1.C < c.O < p_1.O \land p_2.C < p_1.O < p_2.O \land c.C < p_1.C < p_2.C$ |
| `EVENING_STAR` | 3 | $G(p_2) \land B(p_2) \ge 0.7A \land B(p_1) \le 0.3A \land \min(p_1.O,p_1.C) > p_2.C \land R(c) \land B(c) \ge 0.7A \land c.C < \text{mid}(p_2)$ |
| `EVENING_DOJI_STAR` | 3 | Same as `EVENING_STAR` with $B(p_1) \le 0.1A$ |
| `BEARISH_ABANDONED_BABY` | 3 | $G(p_2) \land R(c) \land B(p_1) \le 0.1A \land p_1.L > p_2.H \land p_1.L > c.H$ |
| `BEARISH_TRI_STAR` | 3 | $B(c,p_1,p_2) \le 0.1A \land p_1.O > p_2.C \land p_1.O > c.O$ |
| `THREE_INSIDE_DOWN` | 3 | $G(p_2) \land B(p_2) \ge A \land R(p_1) \land B(p_1) < B(p_2) \land p_1.O \le p_2.C \land p_1.C \ge p_2.O \land R(c) \land c.C < p_1.L$ |
| `THREE_OUTSIDE_DOWN` | 3 | $G(p_2) \land R(p_1) \land p_1.O \ge p_2.C \land p_1.C \le p_2.O \land R(c) \land c.C < p_1.C$ |
| `UPSIDE_GAP_TWO_CROWS` | 3 | $G(p_2) \land B(p_2) \ge A \land R(p_1) \land \min(p_1.O,p_1.C) > p_2.C \land R(c) \land c.O > p_1.O \land c.C < p_1.C \land c.C > p_2.C$ |
| `IDENTICAL_THREE_CROWS` | 3 | $R(c,p_1,p_2) \land \lvert c.O - p_1.C \rvert \le 0.1A \land \lvert p_1.O - p_2.C \rvert \le 0.1A$ |
| `DELIBERATION` | 3 | $G(p_2,p_1,c) \land B(p_2),B(p_1) \ge A \land B(c) \le 0.5A \land c.O > p_1.C$ |
| `ADVANCE_BLOCK` | 3 | $G(c,p_1,p_2) \land B(c) < B(p_1) < B(p_2) \land U(c) > U(p_1) > U(p_2)$ |
| `TWO_CROWS` | 3 | $G(p_2) \land B(p_2) \ge A \land R(p_1) \land p_1.L > p_2.H \land R(c) \land p_1.C \le c.O \le p_1.O \land p_2.O < c.C < p_2.C$ |
| `BEARISH_BREAKAWAY` | 5 | $G(p_4) \land B(p_4) \ge A \land G(p_3,p_2,p_1) \land p_3.L > p_4.H \land p_1.C > p_2.C > p_3.C \land R(c) \land B(c) \ge A \land p_4.H < c.C < p_3.O$ |
| `LADDER_TOP` | 5 | $G(p_4,p_3,p_2,p_1) \land p_2.C > p_3.C > p_4.C \land U(p_1) \ge B(p_1) \land R(c) \land c.O < p_1.O$ |

#### C. `BULLISH_CONTINUATION` (8 Patterns)
| Enum Name | Bars | Exact Code Condition |
| :--- | :---: | :--- |
| `BULLISH_SEPARATING_LINES` | 2 | $R(p_1) \land G(c) \land \lvert c.O - p_1.O \rvert \le 0.05A$ |
| `BULLISH_ON_NECK_LINE` | 2 | $R(p_1) \land G(c) \land c.O < p_1.L \land \lvert c.C - p_1.L \rvert \le 0.05A$ |
| `BULLISH_IN_NECK_LINE` | 2 | $R(p_1) \land G(c) \land c.O < p_1.L \land \lvert c.C - p_1.C \rvert \le 0.05A$ |
| `UPSIDE_TASUKI_GAP` | 3 | $G(p_2,p_1) \land p_1.O > p_2.C \land R(c) \land p_1.O < c.O < p_1.C \land p_2.C < c.C < p_1.O$ |
| `BULLISH_SIDE_BY_SIDE_WHITE_LINES` | 3 | $G(p_2,p_1,c) \land p_1.O > p_2.C \land c.O > p_2.C \land \lvert p_1.O - c.O \rvert \le 0.1A \land \lvert p_1.C - c.C \rvert \le 0.1A$ |
| `UPSIDE_GAP_THREE_METHODS` | 3 | $G(p_2,p_1) \land p_1.O > p_2.C \land R(c) \land c.O < p_1.C \land c.C \le p_2.C$ |
| `BULLISH_THREE_LINE_STRIKE` | 4 | $G(p_3,p_2,p_1) \land p_1.C > p_2.C > p_3.C \land R(c) \land c.O \ge p_1.C \land c.C \le p_3.O$ |
| `RISING_THREE_METHODS` | 5 | $G(p_4) \land B(p_4) \ge A \land R(p_3,p_2,p_1)$ inside $(p_4.L, p_4.H) \land G(c) \land B(c) \ge A \land c.C > p_4.H$ |

#### D. `BEARISH_CONTINUATION` (8 Patterns)
| Enum Name | Bars | Exact Code Condition |
| :--- | :---: | :--- |
| `BEARISH_SEPARATING_LINES` | 2 | $G(p_1) \land R(c) \land \lvert c.O - p_1.O \rvert \le 0.05A$ |
| `BEARISH_ON_NECK_LINE` | 2 | $R(p_1) \land B(p_1) \ge A \land G(c) \land c.O < p_1.L \land \lvert c.C - p_1.L \rvert \le 0.05A$ |
| `BEARISH_IN_NECK_LINE` | 2 | $R(p_1) \land B(p_1) \ge A \land G(c) \land c.O < p_1.L \land c.C \ge p_1.C \land \lvert c.C - p_1.C \rvert \le 0.05A$ |
| `DOWNSIDE_TASUKI_GAP` | 3 | $R(p_2,p_1) \land p_1.O < p_2.C \land G(c) \land p_1.C < c.O < p_1.O \land p_1.O < c.C < p_2.C$ |
| `BEARISH_SIDE_BY_SIDE_WHITE_LINES` | 3 | $R(p_2) \land G(p_1,c) \land p_1.C < p_2.L \land c.C < p_2.L \land \lvert p_1.O - c.O \rvert \le 0.1A \land \lvert p_1.C - c.C \rvert \le 0.1A$ |
| `DOWNSIDE_GAP_THREE_METHODS` | 3 | $R(p_2,p_1) \land p_1.O < p_2.C \land G(c) \land c.O > p_1.C \land c.C \ge p_2.C$ |
| `BEARISH_THREE_LINE_STRIKE` | 4 | $R(p_3,p_2,p_1) \land p_1.C < p_2.C < p_3.C \land G(c) \land c.O \le p_1.C \land c.C \ge p_3.O$ |
| `FALLING_THREE_METHODS` | 5 | $R(p_4) \land B(p_4) \ge A \land G(p_3,p_2,p_1)$ inside $(p_4.L, p_4.H) \land R(c) \land B(c) \ge A \land c.C < p_4.L$ |

---

## 4. Code-Derived Mermaid Flowchart

### 4.1 Master Incremental Scanning & Persistence Flow

```mermaid
flowchart TD
    Start["Step 3 (DAILY) / Step 8 (WEEKLY): CandlestickPatternCalculator"] --> Gate{"shouldRun(timeframe)?"}
    Gate -- No --> Skip["Skip step"]
    Gate -- Yes --> LoadTargets["DAILY: pending tickers only; WEEKLY: all active tickers"]
    LoadTargets --> Loop["For each ticker (REQUIRES_NEW via selfProxy)"]
    Loop --> LoadBars["Load full OHLCV bars ASC"]
    LoadBars --> MinCheck{"bars.size() >= MIN_BARS (5)?"}
    MinCheck -- No --> NextTicker{"More tickers?"}
    MinCheck -- Yes --> FindIdx["lastIndex = findDateIndex(bars, latestCalculatedDate)"]
    FindIdx --> TF{"Timeframe?"}
    TF -- DAILY --> DailyStart["startIndex = (lastIndex != -1) ? max(4, lastIndex + 1) : 4"]
    TF -- WEEKLY --> WeeklyStart["startIndex = (lastIndex != -1) ? max(4, lastIndex) : 4"]
    DailyStart --> HasWork{"startIndex < bars.size()?"}
    WeeklyStart --> HasWork
    HasWork -- No --> NextTicker
    HasWork -- Yes --> BodySma["Compute 14-bar rolling body SMA over [startIndex .. N-1]"]
    BodySma --> Scan["For i = startIndex .. N-1: evaluate all 68 CandlestickPattern values"]
    Scan --> PersistTF{"Timeframe?"}
    PersistTF -- DAILY --> SaveD["Append new matches via dailyCandlestickPatternRepository.saveAll()"]
    PersistTF -- WEEKLY --> DelW["If recomputeStartDate != null: delete >= recomputeStartDate, then saveAll()"]
    SaveD --> NextTicker
    DelW --> NextTicker
    NextTicker -- Yes --> Loop
    NextTicker -- No --> End["Candlestick Step Complete"]
```

### 4.2 Sentiment Family Decision Flows

```mermaid
flowchart TD
    Root["matchesPattern(bars, i, pattern, avgBody)"] --> Fam{"PatternSentiment Family"}

    subgraph BullRev["BULLISH_REVERSAL (26 patterns)"]
        BR1["1-bar: Long White Body, Hammer, Inverted Hammer, Bullish Belt Hold"]
        BR2["2-bar: Engulfing, Harami / Cross, Piercing Line, Doji Star, Meeting Lines, Kicking, Homing Pigeon, Matching Low"]
        BR3["3-bar: Three White Soldiers, Morning / Doji Star, Abandoned Baby, Tri-Star, Three Inside / Outside Up, Unique Three Rivers, Three Stars in South, Stick Sandwich"]
        BR4["4-5 bar: Concealing Swallow, Bullish Breakaway, Ladder Bottom"]
    end

    subgraph BearRev["BEARISH_REVERSAL (26 patterns)"]
        ER1["1-bar: Long Black Body, Shooting Star, Bearish Belt Hold"]
        ER2["2-bar: Hanging Man (confirmed red), Engulfing, Harami / Cross, Dark Cloud Cover, Doji Star, Meeting Lines, Kicking, Matching High"]
        ER3["3-bar: Three Black Crows, Evening / Doji Star, Abandoned Baby, Tri-Star, Three Inside / Outside Down, Upside Gap Two Crows, Identical Three Crows, Deliberation, Advance Block, Two Crows"]
        ER4["5-bar: Bearish Breakaway, Ladder Top"]
    end

    subgraph BullCont["BULLISH_CONTINUATION (8 patterns)"]
        BC1["2-bar: Separating Lines, On Neck Line, In Neck Line"]
        BC2["3-bar: Upside Tasuki Gap, Side-by-Side White Lines, Upside Gap Three Methods"]
        BC3["4-5 bar: Bullish Three Line Strike, Rising Three Methods"]
    end

    subgraph BearCont["BEARISH_CONTINUATION (8 patterns)"]
        EC1["2-bar: Separating Lines, On Neck Line, In Neck Line"]
        EC2["3-bar: Downside Tasuki Gap, Side-by-Side White Lines, Downside Gap Three Methods"]
        EC3["4-5 bar: Bearish Three Line Strike, Falling Three Methods"]
    end

    Fam -- BULLISH_REVERSAL --> BR1
    Fam -- BEARISH_REVERSAL --> ER1
    Fam -- BULLISH_CONTINUATION --> BC1
    Fam -- BEARISH_CONTINUATION --> EC1
```

---

## 5. Edge Cases & Timeframe Nuances

- **Minimum Window (`MIN_BARS = 5`):** Tickers with fewer than 5 bars are skipped without error because 5-bar formations (`BULLISH_BREAKAWAY`, `RISING_THREE_METHODS`, `LADDER_BOTTOM`, etc.) require indices `i - 4` through `i`.
- **Division-by-Zero Safety:** Total candle range (`high - low`) is never used as a denominator, and all body/shadow proportion checks are formulated as multiplications (e.g., `lowerShadow >= 2.0 * curBody`), guaranteeing zero `ArithmeticException`s on doji or zero-range candles. The only divisions are midpoint `/ 2` and rolling SMA `/ count` (`count >= 1`).
- **Simultaneous Multi-Pattern Matches:** `findMatches` tests every `CandlestickPattern` enum value independently on each bar. Multiple patterns can legitimately be recorded on the same `(ticker_id, price_date)` (e.g., `MORNING_DOJI_STAR` also satisfies `MORNING_STAR`; `INVERTED_HAMMER` and `SHOOTING_STAR` share identical single-bar geometry because no prior-trend filter is applied).
- **Daily Append-Only vs. Weekly 1-Week Refresh:**
  - `Timeframe.DAILY` starts at `max(4, lastIndex + 1)` and never mutates prior dates.
  - `Timeframe.WEEKLY` starts at `max(4, lastIndex)` and executes an atomic `@Modifying(flushAutomatically = true)` `deleteByTickerAndPriceDateGreaterThanEqual(ticker, recomputeStartDate)` before `saveAll(...)` so patterns on an in-progress Monday–Friday candle update cleanly without violating `uk_weekly_candlestick_patterns`.
