package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.engine.configs.TradeDecisionConfig;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates Daily Stochastic (14, 3, 3) crossovers with Avoid-Extremes band filtering.
 *
 * <ul>
 *   <li><b>BUY:</b> Positive Crossover ({@code %K} crosses above {@code %D}) when {@code %K <
 *       upperBand (80)}.
 *   <li><b>SELL:</b> Negative Crossover ({@code %K} crosses below {@code %D}) when {@code %K >
 *       lowerBand (20)}.
 *   <li><b>HOLD:</b> No crossover, or crossover occurs inside an extreme zone.
 * </ul>
 */
@Component
@Order(2)
public class DailyStochasticTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_STOCHASTIC";
  public static final int REQUIRED_BARS = 2;

  public static final String CONDITION_POSITIVE_CROSSOVER = "POSITIVE_CROSSOVER";
  public static final String CONDITION_NEGATIVE_CROSSOVER = "NEGATIVE_CROSSOVER";
  public static final String CONDITION_OVERBOUGHT_FILTERED = "OVERBOUGHT_FILTERED";
  public static final String CONDITION_OVERSOLD_FILTERED = "OVERSOLD_FILTERED";
  public static final String CONDITION_NO_CROSSOVER = "NO_CROSSOVER";

  private final TradeDecisionConfig tradeDecisionConfig;

  public DailyStochasticTradeRule(TradeDecisionConfig tradeDecisionConfig) {
    this.tradeDecisionConfig = tradeDecisionConfig;
  }

  @Override
  public String getRuleName() {
    return RULE_NAME;
  }

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    List<Map<String, BigDecimal>> bars = context.dailyStochasticBars();
    if (bars.size() >= REQUIRED_BARS) {
      int lastIndex = bars.size() - 1;
      Map<String, BigDecimal> currentBar = bars.get(lastIndex);
      Map<String, BigDecimal> previousBar = bars.get(lastIndex - 1);

      String fastLineKey = IndicatorValueKey.K.getValue();
      String slowLineKey = IndicatorValueKey.D.getValue();

      BigDecimal currentK = currentBar.get(fastLineKey);
      BigDecimal currentD = currentBar.get(slowLineKey);
      BigDecimal previousK = previousBar.get(fastLineKey);
      BigDecimal previousD = previousBar.get(slowLineKey);

      if (currentK != null && currentD != null && previousK != null && previousD != null) {
        return evaluateValues(currentK, currentD, previousK, previousD);
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(
      BigDecimal currentK, BigDecimal currentD, BigDecimal previousK, BigDecimal previousD) {
    Map<String, BigDecimal> values =
        Map.of(
            "k", currentK,
            "d", currentD,
            "prevK", previousK,
            "prevD", previousD);

    if (previousK.compareTo(previousD) <= 0 && currentK.compareTo(currentD) > 0) {
      if (currentK.compareTo(tradeDecisionConfig.getStochasticUpperBand()) < 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.BUY, CONDITION_POSITIVE_CROSSOVER, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, CONDITION_OVERBOUGHT_FILTERED, values);
      }
    } else if (previousK.compareTo(previousD) >= 0 && currentK.compareTo(currentD) < 0) {
      if (currentK.compareTo(tradeDecisionConfig.getStochasticLowerBand()) > 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.SELL, CONDITION_NEGATIVE_CROSSOVER, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, CONDITION_OVERSOLD_FILTERED, values);
      }
    } else {
      return TradeRuleResult.signal(RULE_NAME, TradeAction.HOLD, CONDITION_NO_CROSSOVER, values);
    }
  }
}
