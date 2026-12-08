package com.alphaflow.engine.decisions;

import java.math.BigDecimal;

/** Lightweight OHLCV candle fields required for candle-color and heavy-volume evaluation. */
public record DailyCandleSnapshot(BigDecimal open, BigDecimal close, BigDecimal volume) {}
