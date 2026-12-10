package com.alphaflow.engine.decisions.traderules;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.decisions.DailyCandleSnapshot;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Evaluates persisted daily candlestick patterns combined with persisted Dow Theory market trend.
 *
 * <ul>
 *   <li><b>BUY:</b> Eligible bullish reversal pattern without any conflicting bearish pattern.
 *   <li><b>SELL:</b> Eligible bearish reversal pattern without any conflicting bullish pattern.
 *   <li><b>HOLD:</b> Zero eligible patterns or conflicting bullish and bearish patterns on the same
 *       date.
 * </ul>
 */
@Component
@Order(6)
public class DailyCandlestickTradeRule implements TradeRule {

  public static final String RULE_NAME = "DAILY_CANDLESTICK";
  public static final int REQUIRED_BARS = 1;

  private static final List<CandlestickPattern> BUY_PRECEDENCE =
      List.of(
          CandlestickPattern.MORNING_STAR,
          CandlestickPattern.MORNING_DOJI_STAR,
          CandlestickPattern.BULLISH_ENGULFING,
          CandlestickPattern.PIERCING_LINE,
          CandlestickPattern.BULLISH_HARAMI,
          CandlestickPattern.BULLISH_MARUBOZU,
          CandlestickPattern.HAMMER,
          CandlestickPattern.INVERTED_HAMMER);

  private static final List<CandlestickPattern> SELL_PRECEDENCE =
      List.of(
          CandlestickPattern.EVENING_STAR,
          CandlestickPattern.EVENING_DOJI_STAR,
          CandlestickPattern.BEARISH_ENGULFING,
          CandlestickPattern.DARK_CLOUD_COVER,
          CandlestickPattern.HANGING_MAN,
          CandlestickPattern.BEARISH_HARAMI,
          CandlestickPattern.BEARISH_MARUBOZU,
          CandlestickPattern.SHOOTING_STAR);

  private static final Set<CandlestickPattern> BOTTOM_ONLY_PATTERNS =
      EnumSet.of(
          CandlestickPattern.BULLISH_HARAMI,
          CandlestickPattern.HAMMER,
          CandlestickPattern.INVERTED_HAMMER);

  private static final Set<CandlestickPattern> TOP_ONLY_PATTERNS =
      EnumSet.of(
          CandlestickPattern.HANGING_MAN,
          CandlestickPattern.BEARISH_HARAMI,
          CandlestickPattern.SHOOTING_STAR);

  private static final Map<CandlestickPattern, TradeRuleCondition> PATTERN_CONDITIONS =
      Map.ofEntries(
          Map.entry(CandlestickPattern.MORNING_STAR, TradeRuleCondition.CANDLESTICK_MORNING_STAR),
          Map.entry(
              CandlestickPattern.MORNING_DOJI_STAR,
              TradeRuleCondition.CANDLESTICK_MORNING_DOJI_STAR),
          Map.entry(
              CandlestickPattern.BULLISH_ENGULFING,
              TradeRuleCondition.CANDLESTICK_BULLISH_ENGULFING),
          Map.entry(CandlestickPattern.PIERCING_LINE, TradeRuleCondition.CANDLESTICK_PIERCING_LINE),
          Map.entry(
              CandlestickPattern.BULLISH_HARAMI, TradeRuleCondition.CANDLESTICK_BULLISH_HARAMI),
          Map.entry(
              CandlestickPattern.BULLISH_MARUBOZU, TradeRuleCondition.CANDLESTICK_BULLISH_MARUBOZU),
          Map.entry(CandlestickPattern.HAMMER, TradeRuleCondition.CANDLESTICK_HAMMER),
          Map.entry(
              CandlestickPattern.INVERTED_HAMMER, TradeRuleCondition.CANDLESTICK_INVERTED_HAMMER),
          Map.entry(CandlestickPattern.EVENING_STAR, TradeRuleCondition.CANDLESTICK_EVENING_STAR),
          Map.entry(
              CandlestickPattern.EVENING_DOJI_STAR,
              TradeRuleCondition.CANDLESTICK_EVENING_DOJI_STAR),
          Map.entry(
              CandlestickPattern.BEARISH_ENGULFING,
              TradeRuleCondition.CANDLESTICK_BEARISH_ENGULFING),
          Map.entry(
              CandlestickPattern.DARK_CLOUD_COVER, TradeRuleCondition.CANDLESTICK_DARK_CLOUD_COVER),
          Map.entry(CandlestickPattern.HANGING_MAN, TradeRuleCondition.CANDLESTICK_HANGING_MAN),
          Map.entry(
              CandlestickPattern.BEARISH_HARAMI, TradeRuleCondition.CANDLESTICK_BEARISH_HARAMI),
          Map.entry(
              CandlestickPattern.BEARISH_MARUBOZU, TradeRuleCondition.CANDLESTICK_BEARISH_MARUBOZU),
          Map.entry(
              CandlestickPattern.SHOOTING_STAR, TradeRuleCondition.CANDLESTICK_SHOOTING_STAR));

  @Override
  public TradeRuleResult evaluate(TradeDecisionContext context) {
    List<DailyCandleSnapshot> candles = context.dailyCandles();
    DowTrend trend = context.dailyTrend();

    if (candles.size() >= REQUIRED_BARS && trend != null) {
      DailyCandleSnapshot currentCandle = candles.getLast();
      if (currentCandle.open() != null
          && currentCandle.high() != null
          && currentCandle.low() != null
          && currentCandle.close() != null) {
        return evaluatePatterns(currentCandle, context.dailyCandlestickPatterns(), trend);
      } else {
        return TradeRuleResult.insufficient(RULE_NAME);
      }
    } else {
      return TradeRuleResult.insufficient(RULE_NAME);
    }
  }

  private TradeRuleResult evaluatePatterns(
      DailyCandleSnapshot candle, List<CandlestickPattern> patterns, DowTrend trend) {
    Map<String, BigDecimal> values =
        Map.of(
            TradeRuleValueKey.OPEN.getValue(), candle.open(),
            TradeRuleValueKey.HIGH.getValue(), candle.high(),
            TradeRuleValueKey.LOW.getValue(), candle.low(),
            TradeRuleValueKey.CLOSE.getValue(), candle.close());

    Set<CandlestickPattern> detected =
        patterns.isEmpty() ? EnumSet.noneOf(CandlestickPattern.class) : EnumSet.copyOf(patterns);

    CandlestickPattern bestBuy =
        findBestMatch(BUY_PRECEDENCE, detected, BOTTOM_ONLY_PATTERNS, trend, DowTrend.DOWNTREND);
    CandlestickPattern bestSell =
        findBestMatch(SELL_PRECEDENCE, detected, TOP_ONLY_PATTERNS, trend, DowTrend.UPTREND);

    if (bestBuy != null && bestSell == null) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.BUY, PATTERN_CONDITIONS.get(bestBuy), values);
    } else if (bestSell != null && bestBuy == null) {
      return TradeRuleResult.signal(
          RULE_NAME, TradeAction.SELL, PATTERN_CONDITIONS.get(bestSell), values);
    } else {
      return TradeRuleResult.hold(RULE_NAME, values);
    }
  }

  private CandlestickPattern findBestMatch(
      List<CandlestickPattern> precedenceOrder,
      Set<CandlestickPattern> detected,
      Set<CandlestickPattern> trendGatedPatterns,
      DowTrend currentTrend,
      DowTrend requiredTrend) {
    for (CandlestickPattern candidate : precedenceOrder) {
      if (detected.contains(candidate)
          && (!trendGatedPatterns.contains(candidate) || currentTrend == requiredTrend)) {
        return candidate;
      }
    }
    return null;
  }
}
