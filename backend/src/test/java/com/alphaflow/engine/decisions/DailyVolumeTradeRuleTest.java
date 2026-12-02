package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DailyVolumeTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final OscillatorBands DEFAULT_BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));

  private final DailyVolumeTradeRule rule = new DailyVolumeTradeRule();

  @Test
  void testRuleName() {
    assertEquals(DailyVolumeTradeRule.RULE_NAME, rule.getRuleName());
  }

  @Test
  void testGreenCandleWithHeavyVolumeReturnsBuy() {
    TradeDecisionContext context =
        contextWith(
            List.of(candle("100", "102", "1000000"), candle("102", "105", "2500000")),
            List.of(smaBar("1500000"), smaBar("1600000")));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.VOLUME_GREEN_HEAVY.name(), result.condition());
    assertEquals(
        new BigDecimal("2500000"), result.values().get(TradeRuleValueKey.VOLUME.getValue()));
    assertEquals(
        new BigDecimal("1000000"), result.values().get(TradeRuleValueKey.PREV_VOLUME.getValue()));
    assertEquals(
        new BigDecimal("1600000"), result.values().get(TradeRuleValueKey.VOLUME_SMA.getValue()));
    assertEquals(
        new BigDecimal("1500000"),
        result.values().get(TradeRuleValueKey.PREV_VOLUME_SMA.getValue()));
  }

  @Test
  void testRedCandleWithHeavyVolumeReturnsSell() {
    TradeDecisionContext context =
        contextWith(
            List.of(candle("100", "102", "1000000"), candle("105", "101", "2500000")),
            List.of(smaBar("1500000"), smaBar("1600000")));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.VOLUME_RED_HEAVY.name(), result.condition());
  }

  @Test
  void testDojiOrNonHeavyVolumeReturnsDefaultHoldWithNullCondition() {
    // Doji candle (open == close) with heavy volume -> HOLD
    TradeRuleResult doji =
        rule.evaluate(
            contextWith(
                List.of(candle("100", "101", "1000000"), candle("105", "105", "2500000")),
                List.of(smaBar("1500000"), smaBar("1600000"))));
    assertTrue(doji.sufficientData());
    assertEquals(TradeAction.HOLD, doji.action());
    assertNull(doji.condition());

    // Volume equal to SMA -> not heavy -> HOLD
    TradeRuleResult equalVol =
        rule.evaluate(
            contextWith(
                List.of(candle("100", "101", "1000000"), candle("102", "108", "1600000")),
                List.of(smaBar("1500000"), smaBar("1600000"))));
    assertTrue(equalVol.sufficientData());
    assertEquals(TradeAction.HOLD, equalVol.action());
    assertNull(equalVol.condition());

    // Volume below SMA -> HOLD
    TradeRuleResult lightVol =
        rule.evaluate(
            contextWith(
                List.of(candle("100", "101", "1000000"), candle("108", "102", "1200000")),
                List.of(smaBar("1500000"), smaBar("1600000"))));
    assertTrue(lightVol.sufficientData());
    assertEquals(TradeAction.HOLD, lightVol.action());
    assertNull(lightVol.condition());
  }

  @Test
  void testInsufficientBarsOrNullFieldsReturnInsufficient() {
    DailyCandleSnapshot validCandle = candle("100", "105", "2000000");
    List<DailyCandleSnapshot> twoCandles = List.of(validCandle, validCandle);
    List<Map<String, BigDecimal>> twoSmas = List.of(smaBar("1500000"), smaBar("1500000"));

    assertFalse(rule.evaluate(contextWith(List.of(validCandle), twoSmas)).sufficientData());
    assertFalse(
        rule.evaluate(contextWith(twoCandles, List.of(smaBar("1500000")))).sufficientData());

    DailyCandleSnapshot nullOpen =
        new DailyCandleSnapshot(null, BigDecimal.TEN, BigDecimal.valueOf(2000));
    DailyCandleSnapshot nullClose =
        new DailyCandleSnapshot(BigDecimal.TEN, null, BigDecimal.valueOf(2000));
    DailyCandleSnapshot nullVol = new DailyCandleSnapshot(BigDecimal.TEN, BigDecimal.TEN, null);

    assertFalse(rule.evaluate(contextWith(List.of(validCandle, nullOpen), twoSmas)).sufficientData());
    assertFalse(
        rule.evaluate(contextWith(List.of(validCandle, nullClose), twoSmas)).sufficientData());
    assertFalse(rule.evaluate(contextWith(List.of(validCandle, nullVol), twoSmas)).sufficientData());
    assertFalse(rule.evaluate(contextWith(List.of(nullVol, validCandle), twoSmas)).sufficientData());
    assertFalse(
        rule.evaluate(contextWith(twoCandles, List.of(smaBar("1500000"), Map.of())))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(twoCandles, List.of(Map.of(), smaBar("1500000"))))
            .sufficientData());
  }

  private TradeDecisionContext contextWith(
      List<DailyCandleSnapshot> candles, List<Map<String, BigDecimal>> volumeSmaBars) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(),
        List.of(),
        List.of(),
        EmaSeriesWindow.empty(),
        volumeSmaBars,
        candles,
        DEFAULT_BANDS);
  }

  private DailyCandleSnapshot candle(String open, String close, String volume) {
    return new DailyCandleSnapshot(
        new BigDecimal(open), new BigDecimal(close), new BigDecimal(volume));
  }

  private Map<String, BigDecimal> smaBar(String value) {
    return Map.of(IndicatorValueKey.VALUE.getValue(), new BigDecimal(value));
  }
}
