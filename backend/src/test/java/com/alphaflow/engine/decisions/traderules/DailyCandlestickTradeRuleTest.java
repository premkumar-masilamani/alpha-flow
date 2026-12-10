package com.alphaflow.engine.decisions.traderules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCategory;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.decisions.DailyCandleSnapshot;
import com.alphaflow.engine.decisions.EmaSeriesWindow;
import com.alphaflow.engine.decisions.OscillatorBands;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class DailyCandlestickTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2025, 6, 10);
  private static final OscillatorBands BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));
  private static final DailyCandleSnapshot SAMPLE_CANDLE =
      new DailyCandleSnapshot(
          new BigDecimal("182.4000"),
          new BigDecimal("183.1000"),
          new BigDecimal("178.2000"),
          new BigDecimal("182.9000"),
          new BigDecimal("1500000"));

  private final DailyCandlestickTradeRule rule = new DailyCandlestickTradeRule();

  @Test
  void categoryIsSignal() {
    assertEquals(TradeRuleCategory.SIGNAL, rule.getCategory());
  }

  @ParameterizedTest
  @CsvSource({
    "MORNING_STAR, CANDLESTICK_MORNING_STAR",
    "MORNING_DOJI_STAR, CANDLESTICK_MORNING_DOJI_STAR",
    "BULLISH_ENGULFING, CANDLESTICK_BULLISH_ENGULFING",
    "PIERCING_LINE, CANDLESTICK_PIERCING_LINE",
    "BULLISH_MARUBOZU, CANDLESTICK_BULLISH_MARUBOZU"
  })
  void trendAgnosticBuyPatternsReturnBuyAcrossAllTrends(
      CandlestickPattern pattern, TradeRuleCondition expectedCondition) {
    for (DowTrend trend : DowTrend.values()) {
      TradeRuleResult result =
          rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(pattern), trend));

      assertTrue(result.sufficientData());
      assertEquals(DailyCandlestickTradeRule.RULE_NAME, result.ruleName());
      assertEquals(TradeAction.BUY, result.action());
      assertEquals(expectedCondition.name(), result.condition());
      assertOhlcValues(result);
    }
  }

  @ParameterizedTest
  @CsvSource({
    "EVENING_STAR, CANDLESTICK_EVENING_STAR",
    "EVENING_DOJI_STAR, CANDLESTICK_EVENING_DOJI_STAR",
    "BEARISH_ENGULFING, CANDLESTICK_BEARISH_ENGULFING",
    "DARK_CLOUD_COVER, CANDLESTICK_DARK_CLOUD_COVER",
    "BEARISH_MARUBOZU, CANDLESTICK_BEARISH_MARUBOZU"
  })
  void trendAgnosticSellPatternsReturnSellAcrossAllTrends(
      CandlestickPattern pattern, TradeRuleCondition expectedCondition) {
    for (DowTrend trend : DowTrend.values()) {
      TradeRuleResult result =
          rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(pattern), trend));

      assertTrue(result.sufficientData());
      assertEquals(TradeAction.SELL, result.action());
      assertEquals(expectedCondition.name(), result.condition());
      assertOhlcValues(result);
    }
  }

  @ParameterizedTest
  @CsvSource({
    "HAMMER, CANDLESTICK_HAMMER",
    "INVERTED_HAMMER, CANDLESTICK_INVERTED_HAMMER",
    "BULLISH_HARAMI, CANDLESTICK_BULLISH_HARAMI"
  })
  void bottomOnlyPatternsReturnBuyOnlyInDowntrend(
      CandlestickPattern pattern, TradeRuleCondition expectedCondition) {
    TradeRuleResult downtrendResult =
        rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(pattern), DowTrend.DOWNTREND));
    assertTrue(downtrendResult.sufficientData());
    assertEquals(TradeAction.BUY, downtrendResult.action());
    assertEquals(expectedCondition.name(), downtrendResult.condition());

    for (DowTrend nonBottomTrend : List.of(DowTrend.UPTREND, DowTrend.SIDEWAYS)) {
      TradeRuleResult holdResult =
          rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(pattern), nonBottomTrend));
      assertTrue(holdResult.sufficientData());
      assertEquals(TradeAction.HOLD, holdResult.action());
      assertNull(holdResult.condition());
    }
  }

  @ParameterizedTest
  @CsvSource({
    "SHOOTING_STAR, CANDLESTICK_SHOOTING_STAR",
    "HANGING_MAN, CANDLESTICK_HANGING_MAN",
    "BEARISH_HARAMI, CANDLESTICK_BEARISH_HARAMI"
  })
  void topOnlyPatternsReturnSellOnlyInUptrend(
      CandlestickPattern pattern, TradeRuleCondition expectedCondition) {
    TradeRuleResult uptrendResult =
        rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(pattern), DowTrend.UPTREND));
    assertTrue(uptrendResult.sufficientData());
    assertEquals(TradeAction.SELL, uptrendResult.action());
    assertEquals(expectedCondition.name(), uptrendResult.condition());

    for (DowTrend nonTopTrend : List.of(DowTrend.DOWNTREND, DowTrend.SIDEWAYS)) {
      TradeRuleResult holdResult =
          rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(pattern), nonTopTrend));
      assertTrue(holdResult.sufficientData());
      assertEquals(TradeAction.HOLD, holdResult.action());
      assertNull(holdResult.condition());
    }
  }

  @Test
  void multipleSameSideBuyPatternsPickHighestPrecedence() {
    TradeRuleResult result =
        rule.evaluate(
            contextWith(
                List.of(SAMPLE_CANDLE),
                List.of(
                    CandlestickPattern.BULLISH_MARUBOZU,
                    CandlestickPattern.BULLISH_ENGULFING,
                    CandlestickPattern.HAMMER),
                DowTrend.DOWNTREND));

    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.CANDLESTICK_BULLISH_ENGULFING.name(), result.condition());
  }

  @Test
  void multipleSameSideSellPatternsPickHighestPrecedence() {
    TradeRuleResult result =
        rule.evaluate(
            contextWith(
                List.of(SAMPLE_CANDLE),
                List.of(
                    CandlestickPattern.SHOOTING_STAR,
                    CandlestickPattern.EVENING_STAR,
                    CandlestickPattern.BEARISH_MARUBOZU),
                DowTrend.UPTREND));

    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.CANDLESTICK_EVENING_STAR.name(), result.condition());
  }

  @Test
  void conflictingBuyAndSellPatternsReturnHold() {
    TradeRuleResult result =
        rule.evaluate(
            contextWith(
                List.of(SAMPLE_CANDLE),
                List.of(CandlestickPattern.BULLISH_ENGULFING, CandlestickPattern.BEARISH_MARUBOZU),
                DowTrend.SIDEWAYS));

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertNull(result.condition());
    assertOhlcValues(result);
  }

  @ParameterizedTest
  @EnumSource(DowTrend.class)
  void emptyPatternsReturnHoldWithSufficientData(DowTrend trend) {
    TradeRuleResult result = rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(), trend));

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertNull(result.condition());
    assertOhlcValues(result);
  }

  @Test
  void unrelatedPatternsReturnHold() {
    TradeRuleResult result =
        rule.evaluate(
            contextWith(
                List.of(SAMPLE_CANDLE),
                List.of(
                    CandlestickPattern.LONG_WHITE_BODY, CandlestickPattern.RISING_THREE_METHODS),
                DowTrend.UPTREND));

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertNull(result.condition());
  }

  @Test
  void missingCandleOrTrendReturnsInsufficientData() {
    assertFalse(
        rule.evaluate(
                contextWith(List.of(), List.of(CandlestickPattern.HAMMER), DowTrend.DOWNTREND))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(List.of(SAMPLE_CANDLE), List.of(CandlestickPattern.HAMMER), null))
            .sufficientData());
  }

  @Test
  void nullOhlcFieldsReturnInsufficientData() {
    DailyCandleSnapshot nullOpen =
        new DailyCandleSnapshot(
            null, new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("8"), BigDecimal.ONE);
    assertFalse(
        rule.evaluate(contextWith(List.of(nullOpen), List.of(), DowTrend.UPTREND))
            .sufficientData());

    DailyCandleSnapshot nullHigh =
        new DailyCandleSnapshot(
            new BigDecimal("6"), null, new BigDecimal("5"), new BigDecimal("8"), BigDecimal.ONE);
    assertFalse(
        rule.evaluate(contextWith(List.of(nullHigh), List.of(), DowTrend.UPTREND))
            .sufficientData());

    DailyCandleSnapshot nullLow =
        new DailyCandleSnapshot(
            new BigDecimal("6"), new BigDecimal("10"), null, new BigDecimal("8"), BigDecimal.ONE);
    assertFalse(
        rule.evaluate(contextWith(List.of(nullLow), List.of(), DowTrend.UPTREND)).sufficientData());

    DailyCandleSnapshot nullClose =
        new DailyCandleSnapshot(
            new BigDecimal("6"), new BigDecimal("10"), new BigDecimal("5"), null, BigDecimal.ONE);
    assertFalse(
        rule.evaluate(contextWith(List.of(nullClose), List.of(), DowTrend.UPTREND))
            .sufficientData());
  }

  private void assertOhlcValues(TradeRuleResult result) {
    assertEquals(
        0, SAMPLE_CANDLE.open().compareTo(result.values().get(TradeRuleValueKey.OPEN.getValue())));
    assertEquals(
        0, SAMPLE_CANDLE.high().compareTo(result.values().get(TradeRuleValueKey.HIGH.getValue())));
    assertEquals(
        0, SAMPLE_CANDLE.low().compareTo(result.values().get(TradeRuleValueKey.LOW.getValue())));
    assertEquals(
        0,
        SAMPLE_CANDLE.close().compareTo(result.values().get(TradeRuleValueKey.CLOSE.getValue())));
  }

  private TradeDecisionContext contextWith(
      List<DailyCandleSnapshot> candles, List<CandlestickPattern> patterns, DowTrend trend) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(),
        List.of(),
        List.of(),
        new EmaSeriesWindow(List.of(), List.of(), List.of()),
        List.of(),
        candles,
        patterns,
        trend,
        BANDS);
  }
}
