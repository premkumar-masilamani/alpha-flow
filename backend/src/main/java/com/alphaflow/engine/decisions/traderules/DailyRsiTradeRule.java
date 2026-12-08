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
 * Evaluates Daily RSI directional slope with Avoid-Extremes band filtering.
 *
 * <ul>
 *   <li><b>BUY:</b> Uptick ({@code rsi[t] > rsi[t-1]}) when {@code rsi[t] < upperBand}.
 *   <li><b>SELL:</b> Downtick ({@code rsi[t] < rsi[t-1]}) when {@code rsi[t] > lowerBand}.
 *   <li><b>HOLD:</b> Default when neither BUY nor SELL condition holds.
 * </ul>
 */
@Component
@Order(3)
public class DailyRsiTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_RSI";
  public static final int REQUIRED_BARS = 2;

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    List<Map<String, BigDecimal>> bars = context.dailyRsiBars();
    if (bars.size() >= REQUIRED_BARS) {
      int lastIndex = bars.size() - 1;
      String valueKey = IndicatorValueKey.VALUE.getValue();
      BigDecimal currentRsi = bars.get(lastIndex).get(valueKey);
      BigDecimal previousRsi = bars.get(lastIndex - 1).get(valueKey);

      if (currentRsi != null && previousRsi != null) {
        OscillatorBands bands = context.oscillatorBands();
        return evaluateValues(
            currentRsi, previousRsi, bands.rsiUpperBand(), bands.rsiLowerBand());
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(
      BigDecimal currentRsi,
      BigDecimal previousRsi,
      BigDecimal upperBand,
      BigDecimal lowerBand) {
    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.RSI.getValue(), currentRsi,
            TradeRuleValueKey.PREV_RSI.getValue(), previousRsi);

    int slope = currentRsi.compareTo(previousRsi);
    if (slope > 0) {
      if (currentRsi.compareTo(upperBand) < 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.BUY, TradeRuleCondition.RSI_UPTICK, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, TradeRuleCondition.RSI_OVERBOUGHT, values);
      }
    } else if (slope < 0) {
      if (currentRsi.compareTo(lowerBand) > 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.SELL, TradeRuleCondition.RSI_DOWNTICK, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, TradeRuleCondition.RSI_OVERSOLD, values);
      }
    } else {
      return TradeRuleResult.hold(RULE_NAME, values);
    }
  }
}
