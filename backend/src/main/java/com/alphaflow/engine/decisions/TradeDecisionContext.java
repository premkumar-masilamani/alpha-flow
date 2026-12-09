package com.alphaflow.engine.decisions;

import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Immutable evaluation context carrying chronologically ordered indicator snapshots (oldest to
 * newest), daily candle snapshots, persisted daily candlestick patterns, persisted Dow trend, and
 * oscillator band thresholds for a single target trading date.
 */
public record TradeDecisionContext(
    LocalDate evaluationDate,
    List<Map<String, BigDecimal>> weeklyMacdBars,
    List<Map<String, BigDecimal>> dailyStochasticBars,
    List<Map<String, BigDecimal>> dailyRsiBars,
    EmaSeriesWindow dailyEmaWindow,
    List<Map<String, BigDecimal>> dailyVolumeSmaBars,
    List<DailyCandleSnapshot> dailyCandles,
    List<CandlestickPattern> dailyCandlestickPatterns,
    DowTrend dailyTrend,
    OscillatorBands oscillatorBands) {

  public TradeDecisionContext {
    weeklyMacdBars = List.copyOf(weeklyMacdBars);
    dailyStochasticBars = List.copyOf(dailyStochasticBars);
    dailyRsiBars = List.copyOf(dailyRsiBars);
    dailyVolumeSmaBars = List.copyOf(dailyVolumeSmaBars);
    dailyCandles = List.copyOf(dailyCandles);
    dailyCandlestickPatterns = List.copyOf(dailyCandlestickPatterns);
  }
}
