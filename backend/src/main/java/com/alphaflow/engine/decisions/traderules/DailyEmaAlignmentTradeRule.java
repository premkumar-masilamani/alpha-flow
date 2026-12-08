package com.alphaflow.engine.decisions.traderules;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.decisions.EmaSeriesWindow;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates Daily EMA (5 / 13 / 26) alignment and recent crossovers over the last 3 candles.
 *
 * <ul>
 *   <li><b>BUY:</b> Golden Crossover ({@code ema5 > ema13 > ema26}), OR {@code ema5} had a positive
 *       crossover with {@code ema13} or {@code ema26} within the last 3 candles (and remains above
 *       it), without a conflicting sell signal.
 *   <li><b>SELL:</b> Death Crossover ({@code ema5 < ema13 < ema26}), OR {@code ema5} had a negative
 *       crossover with {@code ema13} or {@code ema26} within the last 3 candles (and remains below
 *       it), without a conflicting buy signal.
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
            TradeRuleValueKey.EMA_MEDIUM.getValue(), currentMedium,
            TradeRuleValueKey.EMA_SLOW.getValue(), currentSlow);

    boolean goldenCrossover =
        currentFast.compareTo(currentMedium) > 0 && currentMedium.compareTo(currentSlow) > 0;
    boolean deathCrossover =
        currentFast.compareTo(currentMedium) < 0 && currentMedium.compareTo(currentSlow) < 0;

    boolean recentPco =
        hasPositiveCrossover(fastValues, mediumValues)
            || hasPositiveCrossover(fastValues, slowValues);
    boolean recentNco =
        hasNegativeCrossover(fastValues, mediumValues)
            || hasNegativeCrossover(fastValues, slowValues);

    boolean buySignal = goldenCrossover || recentPco;
    boolean sellSignal = deathCrossover || recentNco;

    if (buySignal && !sellSignal) {
      TradeRuleCondition condition =
          goldenCrossover
              ? TradeRuleCondition.EMA_GOLDEN_CROSSOVER
              : TradeRuleCondition.EMA_POSITIVE_CROSSOVER;
      return TradeRuleResult.signal(RULE_NAME, TradeAction.BUY, condition, values);
    } else if (sellSignal && !buySignal) {
      TradeRuleCondition condition =
          deathCrossover
              ? TradeRuleCondition.EMA_DEATH_CROSSOVER
              : TradeRuleCondition.EMA_NEGATIVE_CROSSOVER;
      return TradeRuleResult.signal(RULE_NAME, TradeAction.SELL, condition, values);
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
