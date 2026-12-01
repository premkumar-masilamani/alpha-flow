package com.alphaflow.engine.decisions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Immutable evaluation context carrying chronologically ordered indicator snapshots (oldest to
 * newest) and oscillator band thresholds sourced from {@code indicator_definitions} for a single
 * target trading date.
 */
public record TradeDecisionContext(
    LocalDate evaluationDate,
    List<Map<String, BigDecimal>> weeklyMacdBars,
    List<Map<String, BigDecimal>> dailyStochasticBars,
    List<Map<String, BigDecimal>> dailyRsiBars,
    BigDecimal stochasticUpperBand,
    BigDecimal stochasticLowerBand,
    BigDecimal rsiUpperBand,
    BigDecimal rsiLowerBand) {

  public TradeDecisionContext {
    weeklyMacdBars = List.copyOf(weeklyMacdBars);
    dailyStochasticBars = List.copyOf(dailyStochasticBars);
    dailyRsiBars = List.copyOf(dailyRsiBars);
  }
}
