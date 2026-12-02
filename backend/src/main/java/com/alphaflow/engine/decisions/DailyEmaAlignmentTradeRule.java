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
 * Evaluates Daily EMA stacking alignment (fast / medium / slow, e.g. 5 / 13 / 26).
 *
 * <ul>
 *   <li><b>BUY:</b> {@code emaFast > emaMedium && emaMedium > emaSlow}.
 *   <li><b>SELL:</b> {@code emaFast < emaMedium && emaMedium < emaSlow}.
 *   <li><b>HOLD:</b> Default when EMAs are not strictly aligned.
 * </ul>
 */
@Component
@Order(4)
public class DailyEmaAlignmentTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_EMA";
  public static final int REQUIRED_BARS = 2;

  @Override
  public String getRuleName() {
    return RULE_NAME;
  }

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    EmaSeriesWindow window = context.dailyEmaWindow();
    List<Map<String, BigDecimal>> fastBars = window.fastBars();
    List<Map<String, BigDecimal>> mediumBars = window.mediumBars();
    List<Map<String, BigDecimal>> slowBars = window.slowBars();

    if (fastBars.size() >= REQUIRED_BARS
        && mediumBars.size() >= REQUIRED_BARS
        && slowBars.size() >= REQUIRED_BARS) {
      String valueKey = IndicatorValueKey.VALUE.getValue();
      BigDecimal currentFast = fastBars.getLast().get(valueKey);
      BigDecimal previousFast = fastBars.get(fastBars.size() - 2).get(valueKey);
      BigDecimal currentMedium = mediumBars.getLast().get(valueKey);
      BigDecimal previousMedium = mediumBars.get(mediumBars.size() - 2).get(valueKey);
      BigDecimal currentSlow = slowBars.getLast().get(valueKey);
      BigDecimal previousSlow = slowBars.get(slowBars.size() - 2).get(valueKey);

      if (currentFast != null
          && previousFast != null
          && currentMedium != null
          && previousMedium != null
          && currentSlow != null
          && previousSlow != null) {
        return evaluateValues(
            currentFast, previousFast, currentMedium, previousMedium, currentSlow, previousSlow);
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(
      BigDecimal currentFast,
      BigDecimal previousFast,
      BigDecimal currentMedium,
      BigDecimal previousMedium,
      BigDecimal currentSlow,
      BigDecimal previousSlow) {
    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.EMA_FAST.getValue(), currentFast,
            TradeRuleValueKey.PREV_EMA_FAST.getValue(), previousFast,
            TradeRuleValueKey.EMA_MEDIUM.getValue(), currentMedium,
            TradeRuleValueKey.PREV_EMA_MEDIUM.getValue(), previousMedium,
            TradeRuleValueKey.EMA_SLOW.getValue(), currentSlow,
            TradeRuleValueKey.PREV_EMA_SLOW.getValue(), previousSlow);

    if (currentFast.compareTo(currentMedium) > 0 && currentMedium.compareTo(currentSlow) > 0) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.BUY, TradeRuleCondition.EMA_BULLISH_ALIGNMENT, values);
    } else if (currentFast.compareTo(currentMedium) < 0
        && currentMedium.compareTo(currentSlow) < 0) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.SELL, TradeRuleCondition.EMA_BEARISH_ALIGNMENT, values);
    } else {
      return TradeRuleResult.hold(RULE_NAME, values);
    }
  }
}
