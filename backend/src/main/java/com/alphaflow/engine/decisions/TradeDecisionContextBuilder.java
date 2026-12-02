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

  /**
   * Resolves the configured MACD, Stochastic, and RSI definitions on CLOSE prices along with their
   * configured {@code upperBand} / {@code lowerBand} thresholds, failing fast if any definition is
   * missing, ambiguous, or has invalid band thresholds.
   */
  public static TradeDecisionIndicatorIds resolveIndicatorIds(
      List<IndicatorDefinition> definitions) {
    IndicatorDefinition macdDef = findUniqueDefinition(definitions, IndicatorType.MACD);
    IndicatorDefinition stochasticDef = findUniqueDefinition(definitions, IndicatorType.STOCHASTIC);
    IndicatorDefinition rsiDef = findUniqueDefinition(definitions, IndicatorType.RSI);

    BigDecimal stochasticUpper = requireBand(stochasticDef, IndicatorParamKey.UPPER_BAND);
    BigDecimal stochasticLower = requireBand(stochasticDef, IndicatorParamKey.LOWER_BAND);
    validateBandOrder(IndicatorType.STOCHASTIC, stochasticLower, stochasticUpper);

    BigDecimal rsiUpper = requireBand(rsiDef, IndicatorParamKey.UPPER_BAND);
    BigDecimal rsiLower = requireBand(rsiDef, IndicatorParamKey.LOWER_BAND);
    validateBandOrder(IndicatorType.RSI, rsiLower, rsiUpper);

    return new TradeDecisionIndicatorIds(
        macdDef.getIndicatorDefinitionId(),
        stochasticDef.getIndicatorDefinitionId(),
        rsiDef.getIndicatorDefinitionId(),
        stochasticUpper,
        stochasticLower,
        rsiUpper,
        rsiLower);
  }

  /**
   * Builds a {@link TradeDecisionContext} for {@code evaluationDate} by aligning weekly and daily
   * indicator windows.
   *
   * <ul>
   *   <li>Up to 2 Weekly MACD bars up to and including {@code evaluationDate}'s ISO week Monday.
   *   <li>Up to 2 Daily Stochastic bars ending exactly on {@code evaluationDate}.
   *   <li>Up to 2 Daily RSI bars ending exactly on {@code evaluationDate}.
   * </ul>
   */
  public static TradeDecisionContext buildContext(
      LocalDate evaluationDate,
      TradeDecisionIndicatorIds indicatorConfig,
      NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacdByDate,
      NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStochasticByDate,
      NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsiByDate) {
    LocalDate weekMonday = evaluationDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    List<Map<String, BigDecimal>> weeklyMacdBars =
        extractTail(weeklyMacdByDate, weekMonday, WeeklyMacdTradeRule.REQUIRED_BARS);

    List<Map<String, BigDecimal>> dailyStochasticBars =
        dailyStochasticByDate.containsKey(evaluationDate)
            ? extractTail(
                dailyStochasticByDate, evaluationDate, DailyStochasticTradeRule.REQUIRED_BARS)
            : List.of();

    List<Map<String, BigDecimal>> dailyRsiBars =
        dailyRsiByDate.containsKey(evaluationDate)
            ? extractTail(dailyRsiByDate, evaluationDate, DailyRsiTradeRule.REQUIRED_BARS)
            : List.of();

    return new TradeDecisionContext(
        evaluationDate,
        weeklyMacdBars,
        dailyStochasticBars,
        dailyRsiBars,
        indicatorConfig.stochasticUpperBand(),
        indicatorConfig.stochasticLowerBand(),
        indicatorConfig.rsiUpperBand(),
        indicatorConfig.rsiLowerBand());
  }

  private static IndicatorDefinition findUniqueDefinition(
      List<IndicatorDefinition> definitions, IndicatorType indicatorType) {
    List<IndicatorDefinition> matches =
        definitions.stream()
            .filter(
                definition ->
                    definition.getIndicatorType() == indicatorType
                        && definition.getSource() == PriceSource.CLOSE)
            .toList();
    if (matches.size() == 1) {
      return matches.getFirst();
    } else {
      throw new IllegalStateException(
          "Expected exactly 1 indicator definition for "
              + indicatorType
              + " on "
              + PriceSource.CLOSE
              + ", found "
              + matches.size());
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

  private static List<Map<String, BigDecimal>> extractTail(
      NavigableMap<LocalDate, Map<String, BigDecimal>> seriesByDate,
      LocalDate anchorDate,
      int maxBars) {
    NavigableMap<LocalDate, Map<String, BigDecimal>> eligible =
        seriesByDate.headMap(anchorDate, true);
    List<Map<String, BigDecimal>> tail = new ArrayList<>(maxBars);
    for (Map<String, BigDecimal> values : eligible.descendingMap().values()) {
      tail.add(values);
      if (tail.size() == maxBars) {
        break;
      }
    }
    Collections.reverse(tail);
    return tail;
  }
}
