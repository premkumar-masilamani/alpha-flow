# Alpha Flow

AlphaFlow studies the flow of buying and selling to make better trading decisions.

## Pre-requisites

- Java version 25 (LTS)
- Node version 26
- Docker & Docker Compose (for local PostgreSQL database)

## Local Dev Setup

On a terminal, run:

```bash
make run_database
make run_backend
```

On another terminal, run:

```bash
make run_frontend
```

## Connect to the database

```bash
make connect_database
```

## Architecture & Pipeline Documentation

Code-derived technical architecture and Mermaid flowcharts for every stage of the 11-step AlphaFlow Spring Batch pipeline:

| Stage | Document | Description |
| :--- | :--- | :--- |
| Overview | [Pipeline Architecture Overview](docs/pipeline/overview.md) | Spring Batch `dailyPipelineJob` lifecycle, Steps 1–11 order, `DailyScheduler`, gating, and `REQUIRES_NEW` isolation. |
| Steps 1 & 6 | [Data Ingestion & Weekly Aggregation](docs/pipeline/price-ingestion.md) | Yahoo Finance daily bar ingestion, 7-bar drift detection (`is_stale`), rate limiting, and Monday-keyed weekly rollups. |
| Steps 2 & 7 | [Support & Resistance Engine](docs/pipeline/support-resistance.md) | 4-stage Dow-ATR pipeline: Wilder ATR-14, Close-confirmed swing pivots, two-pointer clustering, lifecycle flips/false breakouts, and non-overlapping suppression. |
| Steps 4 & 9 | [Technical Indicators Engine](docs/pipeline/indicators.md) | Stateful `state JSONB` incremental resume, bulk pre-loading, and formulas/flowcharts for SMA, EMA, RSI, MACD, Stochastic, and Bollinger Bands. |
| Steps 3 & 8 | [Candlestick Pattern Recognition](docs/pipeline/candlestick-patterns.md) | 5-bar sliding window, 14-bar rolling real-body SMA, and all 68 patterns across 4 sentiment families. |
| Steps 5 & 10 | [Chart Pattern & Pivot Detection](docs/pipeline/chart-patterns.md) | Dow-ATR swing detection, prior-trend classification, all 12 `ChartPatternType` rules, breakout/target status state machine, and snapshot retention. |
| Step 11 | [Trade Decision Engine](docs/pipeline/trade-decisions.md) | Multi-timeframe 5-rule synthesis (Weekly MACD, Daily Stochastic, RSI, EMA Alignment, Volume confirmation), strict consensus, conviction levels, and immutable daily persistence. |
