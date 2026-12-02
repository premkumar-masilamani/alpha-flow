package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates Weekly MACD using the MACD line vs Signal line on the aligned weekly bar (including
 * in-progress weeks).
 *
 * <ul>
 *   <li><b>BUY:</b> Positive Crossover ({@code macd} crosses above {@code signal}), Uptick ({@code
 *       macd[t] > macd[t-1]}), or Flat after down ({@code macd[t] == macd[t-1] && macd[t-1] <
 *       macd[t-2]}).
 *   <li><b>SELL:</b> Negative Crossover ({@code macd} crosses below {@code signal}), Downtick
 *       ({@code macd[t] < macd[t-1]}), or Flat after up ({@code macd[t] == macd[t-1] && macd[t-1] >
 *       macd[t-2]}).
 *   <li><b>HOLD:</b> Flat after flat.
 * </ul>
 */
@Component
@Order(1)
public class WeeklyMacdTradeRule implements TradeRule {

  public static final String RULE_NAME = "WEEKLY_MACD";
  public static final int REQUIRED_BARS = 3;

  @Override
  public String getRuleName() {
    return RULE_NAME;
  }

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    List<Map<String, BigDecimal>> bars = context.weeklyMacdBars();
    if (bars.size() >= REQUIRED_BARS) {
      int lastIndex = bars.size() - 1;
      Map<String, BigDecimal> currentBar = bars.get(lastIndex);
      Map<String, BigDecimal> previousBar = bars.get(lastIndex - 1);
      Map<String, BigDecimal> priorBar = bars.get(lastIndex - 2);

      String macdKey = IndicatorValueKey.MACD.getValue();
      String signalKey = IndicatorValueKey.SIGNAL.getValue();

      BigDecimal currentMacd = currentBar.get(macdKey);
      BigDecimal previousMacd = previousBar.get(macdKey);
      BigDecimal priorMacd = priorBar.get(macdKey);
      BigDecimal currentSignal = currentBar.get(signalKey);
      BigDecimal previousSignal = previousBar.get(signalKey);

      if (currentMacd != null
          && previousMacd != null
          && priorMacd != null
          && currentSignal != null
          && previousSignal != null) {
        return evaluateValues(
            currentMacd, previousMacd, priorMacd, currentSignal, previousSignal);
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(
      BigDecimal currentMacd,
      BigDecimal previousMacd,
      BigDecimal priorMacd,
      BigDecimal currentSignal,
      BigDecimal previousSignal) {
    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.MACD.getValue(), currentMacd,
            TradeRuleValueKey.SIGNAL.getValue(), currentSignal,
            TradeRuleValueKey.PREV_MACD.getValue(), previousMacd,
            TradeRuleValueKey.PREV_SIGNAL.getValue(), previousSignal);

    if (previousMacd.compareTo(previousSignal) <= 0 && currentMacd.compareTo(currentSignal) > 0) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.BUY, TradeRuleCondition.MACD_POSITIVE_CROSSOVER, values);
    } else if (previousMacd.compareTo(previousSignal) >= 0
        && currentMacd.compareTo(currentSignal) < 0) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.SELL, TradeRuleCondition.MACD_NEGATIVE_CROSSOVER, values);
    }

    int currentTrend = currentMacd.compareTo(previousMacd);
    if (currentTrend > 0) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, values);
    } else if (currentTrend < 0) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.SELL, TradeRuleCondition.MACD_DOWNTICK, values);
    } else {
      int priorTrend = previousMacd.compareTo(priorMacd);
      if (priorTrend < 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.BUY, TradeRuleCondition.MACD_FLAT_AFTER_DOWN, values);
      } else if (priorTrend > 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.SELL, TradeRuleCondition.MACD_FLAT_AFTER_UP, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, TradeRuleCondition.MACD_FLAT, values);
      }
    }
  }
}
