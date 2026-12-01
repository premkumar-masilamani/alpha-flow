package com.alphaflow.engine.decisions;

import com.alphaflow.persistence.entities.IndicatorDefinition;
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
 * and resolving the required {@link IndicatorDefinition} IDs.
 */
@UtilityClass
public class TradeDecisionContextBuilder {

  public static final Map<String, Integer> MACD_PARAMS =
      Map.of("fast", 12, "slow", 26, "signal", 9);
  public static final Map<String, Integer> STOCHASTIC_PARAMS =
      Map.of("k", 14, "kSmooth", 3, "dSmooth", 3);
  public static final Map<String, Integer> RSI_PARAMS = Map.of("period", 14);

  /**
   * Resolves the three required indicator definitions (MACD 12/26/9, Stochastic 14/3/3, RSI 14) on
   * CLOSE prices, failing fast if any definition is absent.
   */
  public static TradeDecisionIndicatorIds resolveIndicatorIds(
      List<IndicatorDefinition> definitions) {
    Long macdId = findDefinitionId(definitions, IndicatorType.MACD, MACD_PARAMS);
    Long stochasticId = findDefinitionId(definitions, IndicatorType.STOCHASTIC, STOCHASTIC_PARAMS);
    Long rsiId = findDefinitionId(definitions, IndicatorType.RSI, RSI_PARAMS);
    return new TradeDecisionIndicatorIds(macdId, stochasticId, rsiId);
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
        evaluationDate, weeklyMacdBars, dailyStochasticBars, dailyRsiBars);
  }

  private static Long findDefinitionId(
      List<IndicatorDefinition> definitions,
      IndicatorType indicatorType,
      Map<String, Integer> expectedParams) {
    for (IndicatorDefinition definition : definitions) {
      if (definition.getIndicatorType() == indicatorType
          && definition.getSource() == PriceSource.CLOSE
          && expectedParams.equals(definition.getParams())) {
        return definition.getIndicatorDefinitionId();
      }
    }
    throw new IllegalStateException(
        "Required indicator definition not found: " + indicatorType + " CLOSE " + expectedParams);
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
