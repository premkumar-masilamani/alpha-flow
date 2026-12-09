package com.alphaflow.engine.decisions;

import java.math.BigDecimal;

/** Lightweight OHLCV candle fields required for candle-color, candlestick, and volume rules. */
public record DailyCandleSnapshot(
    BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, BigDecimal volume) {}
