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

  public static final Map<String, Integer> MACD_PARAMS = Map.of("fast", 12, "slow", 26, "signal", 9);
  public static final Map<String, Integer> STOCHASTIC_PARAMS =
      Map.of("k", 14, "kSmooth", 3, "dSmooth", 3);
  public static final Map<String, Integer> RSI_PARAMS = Map.of("period", 14);

  /**
   * Resolves the three required indicator definitions (MACD 12/26/9, Stochastic 14/3/3, RSI 14) on
   * CLOSE prices along with their configured {@code upperBand} / {@code lowerBand} thresholds,
   * failing fast if any definition or band threshold is missing or invalid.
   */
  public static TradeDecisionIndicatorIds resolveIndicatorIds(
      List<IndicatorDefinition> definitions) {
    IndicatorDefinition macdDef = findDefinition(definitions, IndicatorType.MACD, MACD_PARAMS);
    IndicatorDefinition stochasticDef =
        findDefinition(definitions, IndicatorType.STOCHASTIC, STOCHASTIC_PARAMS);
    IndicatorDefinition rsiDef = findDefinition(definitions, IndicatorType.RSI, RSI_PARAMS);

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
   *   <li>Up to 3 Weekly MACD bars up to and including {@code evaluationDate}'s ISO week Monday.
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

  private static IndicatorDefinition findDefinition(
      List<IndicatorDefinition> definitions,
      IndicatorType indicatorType,
      Map<String, Integer> requiredParams) {
    for (IndicatorDefinition definition : definitions) {
      if (definition.getIndicatorType() == indicatorType
          && definition.getSource() == PriceSource.CLOSE
          && matchesRequiredParams(definition.getParams(), requiredParams)) {
        return definition;
      }
    }
    throw new IllegalStateException(
        "Required indicator definition not found: "
            + indicatorType
            + " CLOSE "
            + requiredParams);
  }

  private static boolean matchesRequiredParams(
      Map<String, Integer> actualParams, Map<String, Integer> requiredParams) {
    for (Map.Entry<String, Integer> entry : requiredParams.entrySet()) {
      if (!entry.getValue().equals(actualParams.get(entry.getKey()))) {
        return false;
      }
    }
    return true;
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
