package com.alphaflow.engine.decisions.traderules;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCategory;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.decisions.DailyCandleSnapshot;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates Daily candle direction combined with heavy volume ({@code volume > volumeSma}).
 *
 * <ul>
 *   <li><b>BUY:</b> Green candle ({@code close > open}) with heavy volume ({@code volume >
 *       volumeSma}).
 *   <li><b>SELL:</b> Red candle ({@code close < open}) with heavy volume ({@code volume >
 *       volumeSma}).
 *   <li><b>HOLD:</b> Default when volume is not heavy or candle is flat/doji.
 * </ul>
 */
@Component
@Order(5)
public class DailyVolumeTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_VOLUME";
  public static final int REQUIRED_BARS = 1;

  @Override
  public TradeRuleCategory getCategory() {
    return TradeRuleCategory.CONFIRMATION;
  }

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    List<DailyCandleSnapshot> candles = context.dailyCandles();
    List<Map<String, BigDecimal>> volumeSmaBars = context.dailyVolumeSmaBars();

    if (candles.size() >= REQUIRED_BARS && volumeSmaBars.size() >= REQUIRED_BARS) {
      DailyCandleSnapshot currentCandle = candles.getLast();
      BigDecimal currentSma = volumeSmaBars.getLast().get(IndicatorValueKey.VALUE.getValue());

      if (currentCandle.open() != null
          && currentCandle.close() != null
          && currentCandle.volume() != null
          && currentSma != null) {
        return evaluateValues(
            currentCandle.open(), currentCandle.close(), currentCandle.volume(), currentSma);
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluateValues(
      BigDecimal open, BigDecimal close, BigDecimal currentVolume, BigDecimal currentSma) {
    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.VOLUME.getValue(), currentVolume,
            TradeRuleValueKey.VOLUME_SMA.getValue(), currentSma);

    if (currentVolume.signum() <= 0) {
      return TradeRuleResult.notApplicable(RULE_NAME, values);
    } else if (currentVolume.compareTo(currentSma) > 0) {
      int candleDirection = close.compareTo(open);
      if (candleDirection > 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.BUY, TradeRuleCondition.VOLUME_GREEN_HEAVY, values);
      } else if (candleDirection < 0) {
        return TradeRuleResult.signal(
            RULE_NAME, TradeAction.SELL, TradeRuleCondition.VOLUME_RED_HEAVY, values);
      } else {
        return TradeRuleResult.hold(RULE_NAME, values);
      }
    } else {
      return TradeRuleResult.hold(RULE_NAME, values);
    }
  }
}
