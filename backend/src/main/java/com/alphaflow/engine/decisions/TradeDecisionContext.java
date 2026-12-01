package com.alphaflow.engine.decisions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Immutable evaluation context carrying chronologically ordered indicator snapshots (oldest to
 * newest) for a single target trading date.
 */
public record TradeDecisionContext(
    LocalDate evaluationDate,
    List<Map<String, BigDecimal>> weeklyMacdBars,
    List<Map<String, BigDecimal>> dailyStochasticBars,
    List<Map<String, BigDecimal>> dailyRsiBars) {

  public TradeDecisionContext {
    weeklyMacdBars = List.copyOf(weeklyMacdBars);
    dailyStochasticBars = List.copyOf(dailyStochasticBars);
    dailyRsiBars = List.copyOf(dailyRsiBars);
  }
}
