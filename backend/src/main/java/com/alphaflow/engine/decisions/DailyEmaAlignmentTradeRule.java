package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates Daily EMA (5 / 13 / 26) crossover state and recent crossovers over the last 3 candles.
 *
 * <ul>
 *   <li><b>BUY:</b> Fast EMA is in a positive crossover state ({@code emaFast > emaMedium &&
 *       emaFast > emaSlow}), OR {@code emaFast} had a positive crossover with {@code emaMedium} or
 *       {@code emaSlow} within the last 3 candles (and remains above it), without a conflicting
 *       sell signal.
 *   <li><b>SELL:</b> Fast EMA is in a negative crossover state ({@code emaFast < emaMedium &&
 *       emaFast < emaSlow}), OR {@code emaFast} had a negative crossover with {@code emaMedium} or
 *       {@code emaSlow} within the last 3 candles (and remains below it), without a conflicting buy
 *       signal.
 *   <li><b>HOLD:</b> Default when neither BUY nor SELL condition holds (or signals conflict).
 * </ul>
 */
@Component
@Order(4)
public class DailyEmaAlignmentTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_EMA";
  public static final int CROSSOVER_LOOKBACK_CANDLES = 3;
  public static final int REQUIRED_BARS = CROSSOVER_LOOKBACK_CANDLES + 1;

  @Override
  public String getRuleName() {
    return RULE_NAME;
  }

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    EmaSeriesWindow window = context.dailyEmaWindow();
    List<BigDecimal> fastValues = extractTailValues(window.fastBars());
    List<BigDecimal> mediumValues = extractTailValues(window.mediumBars());
    List<BigDecimal> slowValues = extractTailValues(window.slowBars());

    if (!fastValues.isEmpty() && !mediumValues.isEmpty() && !slowValues.isEmpty()) {
      return evaluateSeries(fastValues, mediumValues, slowValues);
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private List<BigDecimal> extractTailValues(List<Map<String, BigDecimal>> bars) {
    if (bars.size() >= REQUIRED_BARS) {
      int startIndex = bars.size() - REQUIRED_BARS;
      String valueKey = IndicatorValueKey.VALUE.getValue();
      List<BigDecimal> extracted = new ArrayList<>(REQUIRED_BARS);
      for (int i = startIndex; i < bars.size(); i++) {
        BigDecimal value = bars.get(i).get(valueKey);
        if (value == null) {
          return List.of();
        }
        extracted.add(value);
      }
      return extracted;
    } else {
      return List.of();
    }
  }

  private TradeRuleResult evaluateSeries(
      List<BigDecimal> fastValues, List<BigDecimal> mediumValues, List<BigDecimal> slowValues) {
    int lastIndex = fastValues.size() - 1;
    BigDecimal currentFast = fastValues.get(lastIndex);
    BigDecimal currentMedium = mediumValues.get(lastIndex);
    BigDecimal currentSlow = slowValues.get(lastIndex);

    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.EMA_FAST.getValue(), currentFast,
            TradeRuleValueKey.PREV_EMA_FAST.getValue(), fastValues.get(lastIndex - 1),
            TradeRuleValueKey.EMA_MEDIUM.getValue(), currentMedium,
            TradeRuleValueKey.PREV_EMA_MEDIUM.getValue(), mediumValues.get(lastIndex - 1),
            TradeRuleValueKey.EMA_SLOW.getValue(), currentSlow,
            TradeRuleValueKey.PREV_EMA_SLOW.getValue(), slowValues.get(lastIndex - 1));

    boolean inPositiveState =
        currentFast.compareTo(currentMedium) > 0 && currentFast.compareTo(currentSlow) > 0;
    boolean inNegativeState =
        currentFast.compareTo(currentMedium) < 0 && currentFast.compareTo(currentSlow) < 0;

    boolean buySignal =
        inPositiveState
            || hasPositiveCrossover(fastValues, mediumValues)
            || hasPositiveCrossover(fastValues, slowValues);
    boolean sellSignal =
        inNegativeState
            || hasNegativeCrossover(fastValues, mediumValues)
            || hasNegativeCrossover(fastValues, slowValues);

    if (buySignal && !sellSignal) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.BUY, TradeRuleCondition.EMA_POSITIVE_CROSSOVER, values);
    } else if (sellSignal && !buySignal) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.SELL, TradeRuleCondition.EMA_NEGATIVE_CROSSOVER, values);
    } else {
      return TradeRuleResult.hold(RULE_NAME, values);
    }
  }

  private boolean hasPositiveCrossover(List<BigDecimal> fast, List<BigDecimal> other) {
    if (fast.getLast().compareTo(other.getLast()) > 0) {
      for (int i = 1; i < fast.size(); i++) {
        if (fast.get(i - 1).compareTo(other.get(i - 1)) <= 0
            && fast.get(i).compareTo(other.get(i)) > 0) {
          return true;
        }
      }
    }
    return false;
  }

  private boolean hasNegativeCrossover(List<BigDecimal> fast, List<BigDecimal> other) {
    if (fast.getLast().compareTo(other.getLast()) < 0) {
      for (int i = 1; i < fast.size(); i++) {
        if (fast.get(i - 1).compareTo(other.get(i - 1)) >= 0
            && fast.get(i).compareTo(other.get(i)) < 0) {
          return true;
        }
      }
    }
    return false;
  }
}
