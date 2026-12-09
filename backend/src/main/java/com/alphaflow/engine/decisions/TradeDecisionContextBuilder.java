package com.alphaflow.engine.decisions;

import com.alphaflow.engine.decisions.traderules.DailyEmaAlignmentTradeRule;
import com.alphaflow.engine.decisions.traderules.DailyRsiTradeRule;
import com.alphaflow.engine.decisions.traderules.DailyStochasticTradeRule;
import com.alphaflow.engine.decisions.traderules.DailyVolumeTradeRule;
import com.alphaflow.engine.decisions.traderules.WeeklyMacdTradeRule;
import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorType;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import lombok.experimental.UtilityClass;

/**
 * Pure helper aligning daily and weekly indicator maps into {@link TradeDecisionContext} instances
 * and resolving oscillator band thresholds from cached {@link IndicatorDefinition}s.
 */
@UtilityClass
public class TradeDecisionContextBuilder {

  /**
   * Extracts and validates the configured {@code upperBand} / {@code lowerBand} thresholds for
   * Stochastic and RSI definitions, failing fast if any threshold is missing or inverted.
   */
  public static OscillatorBands resolveOscillatorBands(
      IndicatorDefinition stochasticDef, IndicatorDefinition rsiDef) {
    BigDecimal stochasticUpper = requireBand(stochasticDef, IndicatorParamKey.UPPER_BAND);
    BigDecimal stochasticLower = requireBand(stochasticDef, IndicatorParamKey.LOWER_BAND);
    validateBandOrder(IndicatorType.STOCHASTIC, stochasticLower, stochasticUpper);

    BigDecimal rsiUpper = requireBand(rsiDef, IndicatorParamKey.UPPER_BAND);
    BigDecimal rsiLower = requireBand(rsiDef, IndicatorParamKey.LOWER_BAND);
    validateBandOrder(IndicatorType.RSI, rsiLower, rsiUpper);

    return new OscillatorBands(stochasticUpper, stochasticLower, rsiUpper, rsiLower);
  }

  /**
   * Builds a {@link TradeDecisionContext} for {@code evaluationDate} by aligning weekly and daily
   * indicator windows and daily candles.
   */
  public static TradeDecisionContext buildContext(
      LocalDate evaluationDate, OscillatorBands oscillatorBands, TradeDecisionSeriesBundle series) {
    LocalDate weekMonday = evaluationDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    List<Map<String, BigDecimal>> weeklyMacdBars =
        extractTail(series.weeklyMacdByDate(), weekMonday, WeeklyMacdTradeRule.REQUIRED_BARS);

    List<Map<String, BigDecimal>> dailyStochasticBars =
        extractDailyTail(
            series.dailyStochasticByDate(), evaluationDate, DailyStochasticTradeRule.REQUIRED_BARS);

    List<Map<String, BigDecimal>> dailyRsiBars =
        extractDailyTail(series.dailyRsiByDate(), evaluationDate, DailyRsiTradeRule.REQUIRED_BARS);

    EmaSeriesWindow dailyEmaWindow =
        new EmaSeriesWindow(
            extractDailyTail(
                series.dailyEmaFastByDate(),
                evaluationDate,
                DailyEmaAlignmentTradeRule.REQUIRED_BARS),
            extractDailyTail(
                series.dailyEmaMediumByDate(),
                evaluationDate,
                DailyEmaAlignmentTradeRule.REQUIRED_BARS),
            extractDailyTail(
                series.dailyEmaSlowByDate(),
                evaluationDate,
                DailyEmaAlignmentTradeRule.REQUIRED_BARS));

    List<Map<String, BigDecimal>> dailyVolumeSmaBars =
        extractDailyTail(
            series.dailyVolumeSmaByDate(), evaluationDate, DailyVolumeTradeRule.REQUIRED_BARS);

    List<DailyCandleSnapshot> dailyCandles =
        extractDailyTail(
            series.dailyCandlesByDate(), evaluationDate, DailyVolumeTradeRule.REQUIRED_BARS);

    List<CandlestickPattern> dailyCandlestickPatterns =
        series.dailyCandlestickPatternsByDate().getOrDefault(evaluationDate, List.of());

    DowTrend dailyTrend = series.dailyTrendsByDate().get(evaluationDate);

    return new TradeDecisionContext(
        evaluationDate,
        weeklyMacdBars,
        dailyStochasticBars,
        dailyRsiBars,
        dailyEmaWindow,
        dailyVolumeSmaBars,
        dailyCandles,
        dailyCandlestickPatterns,
        dailyTrend,
        oscillatorBands);
  }

  private static BigDecimal requireBand(IndicatorDefinition definition, IndicatorParamKey key) {
    Integer value = definition.getParams().get(key.getValue());
    if (value != null) {
      return BigDecimal.valueOf(value);
    } else {
      throw new IllegalStateException(
          "Missing required param '"
              + key.getValue()
              + "' in indicator definition "
              + definition.getIndicatorType());
    }
  }

  private static void validateBandOrder(
      IndicatorType type, BigDecimal lowerBand, BigDecimal upperBand) {
    if (lowerBand.compareTo(upperBand) >= 0) {
      throw new IllegalStateException(
          "Invalid band thresholds for "
              + type
              + ": lowerBand ("
              + lowerBand
              + ") must be < upperBand ("
              + upperBand
              + ")");
    }
  }

  private static <T> List<T> extractDailyTail(
      NavigableMap<LocalDate, T> seriesByDate, LocalDate evaluationDate, int maxBars) {
    if (seriesByDate.containsKey(evaluationDate)) {
      return extractTail(seriesByDate, evaluationDate, maxBars);
    } else {
      return List.of();
    }
  }

  private static <T> List<T> extractTail(
      NavigableMap<LocalDate, T> seriesByDate, LocalDate anchorDate, int maxBars) {
    NavigableMap<LocalDate, T> eligible = seriesByDate.headMap(anchorDate, true);
    List<T> tail = new ArrayList<>(maxBars);
    for (T values : eligible.descendingMap().values()) {
      tail.add(values);
      if (tail.size() == maxBars) {
        break;
      }
    }
    Collections.reverse(tail);
    return tail;
  }
}
