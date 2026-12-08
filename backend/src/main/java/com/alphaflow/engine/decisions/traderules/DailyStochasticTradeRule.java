package com.alphaflow.engine.decisions.traderules;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.decisions.OscillatorBands;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates Daily Stochastic crossover state with Avoid-Extremes band filtering.
 *
 * <ul>
 *   <li><b>BUY:</b> {@code %K > %D} when {@code %K < upperBand}.
 *   <li><b>SELL:</b> {@code %K < %D} when {@code %K > lowerBand}.
 *   <li><b>HOLD:</b> Default when neither BUY nor SELL condition holds.
 * </ul>
 */
@Component
@Order(2)
public class DailyStochasticTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_STOCHASTIC";
  public static final int REQUIRED_BARS = 2;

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
        OscillatorBands bands = context.oscillatorBands();
        return evaluateValues(
            currentK,
            currentD,
            previousK,
            previousD,
            bands.stochasticUpperBand(),
            bands.stochasticLowerBand());
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(
      BigDecimal currentK,
      BigDecimal currentD,
      BigDecimal previousK,
      BigDecimal previousD,
      BigDecimal upperBand,
      BigDecimal lowerBand) {
    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.K.getValue(), currentK,
            TradeRuleValueKey.D.getValue(), currentD,
            TradeRuleValueKey.PREV_K.getValue(), previousK,
            TradeRuleValueKey.PREV_D.getValue(), previousD);

    int currentDiff = currentK.compareTo(currentD);
    if (currentDiff > 0) {
      if (currentK.compareTo(upperBand) < 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.BUY, TradeRuleCondition.STOCHASTIC_POSITIVE_CROSSOVER, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, TradeRuleCondition.STOCHASTIC_OVERBOUGHT, values);
      }
    } else if (currentDiff < 0) {
      if (currentK.compareTo(lowerBand) > 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.SELL, TradeRuleCondition.STOCHASTIC_NEGATIVE_CROSSOVER, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, TradeRuleCondition.STOCHASTIC_OVERSOLD, values);
      }
    } else {
      return TradeRuleResult.hold(RULE_NAME, values);
    }
  }
}
