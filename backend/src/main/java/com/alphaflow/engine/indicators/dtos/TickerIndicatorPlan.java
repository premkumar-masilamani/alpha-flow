package com.alphaflow.engine.indicators.dtos;

import com.alphaflow.persistence.entities.Ticker;
import java.time.LocalDate;
import java.util.Map;

/**
 * Per-ticker execution plan combining latest price date, persisted anchor rows, and tail-window
 * eligibility.
 */
public record TickerIndicatorPlan(
    Ticker ticker,
    LocalDate maxPriceDate,
    Map<Long, IndicatorAnchor> anchorsByDefId,
    boolean useTailWindow) {}
