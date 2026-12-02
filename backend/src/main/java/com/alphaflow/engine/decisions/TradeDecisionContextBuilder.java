package com.alphaflow.engine.decisions;

import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import lombok.experimental.UtilityClass;

/**
 * Pure helper aligning daily and weekly indicator maps into {@link TradeDecisionContext} instances
 * and resolving the required {@link IndicatorDefinition} IDs and band thresholds.
 */
@UtilityClass
public class TradeDecisionContextBuilder {

  public static final int EXPECTED_EMA_DEFINITIONS = 3;

  /**
   * Resolves the configured MACD, Stochastic, RSI, EMA (fast/medium/slow), and Volume SMA
   * definitions along with oscillator {@code upperBand} / {@code lowerBand} thresholds, failing
   * fast if any definition is missing, ambiguous, or has invalid parameters.
   */
  public static TradeDecisionIndicatorIds resolveIndicatorIds(
      List<IndicatorDefinition> definitions) {
    IndicatorDefinition macdDef =
        findUniqueDefinition(definitions, IndicatorType.MACD, PriceSource.CLOSE);
    IndicatorDefinition stochasticDef =
        findUniqueDefinition(definitions, IndicatorType.STOCHASTIC, PriceSource.CLOSE);
    IndicatorDefinition rsiDef =
        findUniqueDefinition(definitions, IndicatorType.RSI, PriceSource.CLOSE);
    List<IndicatorDefinition> emaDefs = findSortedEmaDefinitions(definitions);
    IndicatorDefinition volumeSmaDef =
        findUniqueDefinition(definitions, IndicatorType.SMA, PriceSource.VOLUME);

    BigDecimal stochasticUpper = requireBand(stochasticDef, IndicatorParamKey.UPPER_BAND);
    BigDecimal stochasticLower = requireBand(stochasticDef, IndicatorParamKey.LOWER_BAND);
    validateBandOrder(IndicatorType.STOCHASTIC, stochasticLower, stochasticUpper);

    BigDecimal rsiUpper = requireBand(rsiDef, IndicatorParamKey.UPPER_BAND);
    BigDecimal rsiLower = requireBand(rsiDef, IndicatorParamKey.LOWER_BAND);
    validateBandOrder(IndicatorType.RSI, rsiLower, rsiUpper);

    OscillatorBands oscillatorBands =
        new OscillatorBands(stochasticUpper, stochasticLower, rsiUpper, rsiLower);

    return new TradeDecisionIndicatorIds(
        macdDef.getIndicatorDefinitionId(),
        stochasticDef.getIndicatorDefinitionId(),
        rsiDef.getIndicatorDefinitionId(),
        emaDefs.get(0).getIndicatorDefinitionId(),
        emaDefs.get(1).getIndicatorDefinitionId(),
        emaDefs.get(2).getIndicatorDefinitionId(),
        volumeSmaDef.getIndicatorDefinitionId(),
        oscillatorBands);
  }

  /**
   * Builds a {@link TradeDecisionContext} for {@code evaluationDate} by aligning weekly and daily
   * indicator windows and daily candles.
   */
  public static TradeDecisionContext buildContext(
      LocalDate evaluationDate,
      TradeDecisionIndicatorIds indicatorConfig,
      TradeDecisionSeriesBundle series) {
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

    return new TradeDecisionContext(
        evaluationDate,
        weeklyMacdBars,
        dailyStochasticBars,
        dailyRsiBars,
        dailyEmaWindow,
        dailyVolumeSmaBars,
        dailyCandles,
        indicatorConfig.oscillatorBands());
  }

  private static IndicatorDefinition findUniqueDefinition(
      List<IndicatorDefinition> definitions, IndicatorType indicatorType, PriceSource source) {
    List<IndicatorDefinition> matches =
        definitions.stream()
            .filter(
                definition ->
                    definition.getIndicatorType() == indicatorType
                        && definition.getSource() == source)
            .toList();
    if (matches.size() == 1) {
      return matches.getFirst();
    } else {
      throw new IllegalStateException(
          "Expected exactly 1 indicator definition for "
              + indicatorType
              + " on "
              + source
              + ", found "
              + matches.size());
    }
  }

  private static List<IndicatorDefinition> findSortedEmaDefinitions(
      List<IndicatorDefinition> definitions) {
    List<IndicatorDefinition> matches =
        definitions.stream()
            .filter(
                definition ->
                    definition.getIndicatorType() == IndicatorType.EMA
                        && definition.getSource() == PriceSource.CLOSE)
            .toList();
    if (matches.size() == EXPECTED_EMA_DEFINITIONS) {
      return matches.stream()
          .sorted(Comparator.comparingInt(TradeDecisionContextBuilder::requirePeriod))
          .toList();
    } else {
      throw new IllegalStateException(
          "Expected exactly "
              + EXPECTED_EMA_DEFINITIONS
              + " indicator definitions for "
              + IndicatorType.EMA
              + " on "
              + PriceSource.CLOSE
              + ", found "
              + matches.size());
    }
  }

  private static int requirePeriod(IndicatorDefinition definition) {
    Integer period = definition.getParams().get(IndicatorParamKey.PERIOD.getValue());
    if (period != null) {
      return period;
    } else {
      throw new IllegalStateException(
          "Missing required param '"
              + IndicatorParamKey.PERIOD.getValue()
              + "' in indicator definition "
              + definition.getIndicatorType());
    }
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
