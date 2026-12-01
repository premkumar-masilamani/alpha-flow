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
 * Evaluates Daily RSI (14) directional slope with Avoid-Extremes band filtering.
 *
 * <ul>
 *   <li><b>BUY:</b> Uptick ({@code rsi[t] > rsi[t-1]}) when {@code rsi[t] < upperBand (70)}.
 *   <li><b>SELL:</b> Downtick ({@code rsi[t] < rsi[t-1]}) when {@code rsi[t] > lowerBand (30)}.
 *   <li><b>HOLD:</b> Flat RSI, or movement inside an extreme zone.
 * </ul>
 */
@Component
@Order(3)
public class DailyRsiTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_RSI";
  public static final int REQUIRED_BARS = 2;

  public static final String CONDITION_UPTICK = "UPTICK";
  public static final String CONDITION_DOWNTICK = "DOWNTICK";
  public static final String CONDITION_OVERBOUGHT_FILTERED = "OVERBOUGHT_FILTERED";
  public static final String CONDITION_OVERSOLD_FILTERED = "OVERSOLD_FILTERED";
  public static final String CONDITION_FLAT = "FLAT";

  private final TradeDecisionConfig tradeDecisionConfig;

  public DailyRsiTradeRule(TradeDecisionConfig tradeDecisionConfig) {
    this.tradeDecisionConfig = tradeDecisionConfig;
  }

  @Override
  public String getRuleName() {
    return RULE_NAME;
  }

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    List<Map<String, BigDecimal>> bars = context.dailyRsiBars();
    if (bars.size() >= REQUIRED_BARS) {
      int lastIndex = bars.size() - 1;
      String valueKey = IndicatorValueKey.VALUE.getValue();
      BigDecimal currentRsi = bars.get(lastIndex).get(valueKey);
      BigDecimal previousRsi = bars.get(lastIndex - 1).get(valueKey);

      if (currentRsi != null && previousRsi != null) {
        return evaluateValues(currentRsi, previousRsi);
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(BigDecimal currentRsi, BigDecimal previousRsi) {
    Map<String, BigDecimal> values = Map.of("rsi", currentRsi, "prevRsi", previousRsi);

    int slope = currentRsi.compareTo(previousRsi);
    if (slope > 0) {
      if (currentRsi.compareTo(tradeDecisionConfig.getRsiUpperBand()) < 0) {
        return TradeRuleResult.signal(RULE_NAME, TradeAction.BUY, CONDITION_UPTICK, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, CONDITION_OVERBOUGHT_FILTERED, values);
      }
    } else if (slope < 0) {
      if (currentRsi.compareTo(tradeDecisionConfig.getRsiLowerBand()) > 0) {
        return TradeRuleResult.signal(RULE_NAME, TradeAction.SELL, CONDITION_DOWNTICK, values);
      } else {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.HOLD, CONDITION_OVERSOLD_FILTERED, values);
      }
    } else {
      return TradeRuleResult.signal(RULE_NAME, TradeAction.HOLD, CONDITION_FLAT, values);
    }
  }
}
