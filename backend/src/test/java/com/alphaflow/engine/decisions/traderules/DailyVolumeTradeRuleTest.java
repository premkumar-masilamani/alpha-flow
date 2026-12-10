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
  void testCategoryIsConfirmation() {
    assertEquals(TradeRuleCategory.CONFIRMATION, rule.getCategory());
  }

  @Test
  void testGreenCandleWithHeavyVolumeReturnsBuy() {
    TradeDecisionContext context =
        contextWith(List.of(candle("102", "105", "2500000")), List.of(smaBar("1600000")));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.VOLUME_GREEN_HEAVY.name(), result.condition());
    assertEquals(
        new BigDecimal("2500000"), result.values().get(TradeRuleValueKey.VOLUME.getValue()));
    assertEquals(
        new BigDecimal("1600000"), result.values().get(TradeRuleValueKey.VOLUME_SMA.getValue()));
    assertEquals(2, result.values().size());
  }

  @Test
  void testRedCandleWithHeavyVolumeReturnsSell() {
    TradeDecisionContext context =
        contextWith(List.of(candle("105", "101", "2500000")), List.of(smaBar("1600000")));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.VOLUME_RED_HEAVY.name(), result.condition());
  }

  @Test
  void testDojiOrNonHeavyVolumeReturnsDefaultHoldWithNullCondition() {
    TradeRuleResult doji =
        rule.evaluate(
            contextWith(List.of(candle("105", "105", "2500000")), List.of(smaBar("1600000"))));
    assertTrue(doji.sufficientData());
    assertEquals(TradeAction.HOLD, doji.action());
    assertNull(doji.condition());

    TradeRuleResult equalVol =
        rule.evaluate(
            contextWith(List.of(candle("102", "108", "1600000")), List.of(smaBar("1600000"))));
    assertTrue(equalVol.sufficientData());
    assertEquals(TradeAction.HOLD, equalVol.action());
    assertNull(equalVol.condition());

    TradeRuleResult lightVol =
        rule.evaluate(
            contextWith(List.of(candle("108", "102", "1200000")), List.of(smaBar("1600000"))));
    assertTrue(lightVol.sufficientData());
    assertEquals(TradeAction.HOLD, lightVol.action());
    assertNull(lightVol.condition());
  }

  @Test
  void testZeroVolumeReturnsNotApplicableWithNullAction() {
    TradeRuleResult zeroVol =
        rule.evaluate(contextWith(List.of(candle("100", "105", "0")), List.of(smaBar("316700"))));
    assertTrue(zeroVol.sufficientData());
    assertNull(zeroVol.action());
    assertNull(zeroVol.condition());
  }

  @Test
  void testInsufficientBarsOrNullFieldsReturnInsufficient() {
    DailyCandleSnapshot validCandle = candle("100", "105", "2000000");
    List<DailyCandleSnapshot> oneCandle = List.of(validCandle);
    List<Map<String, BigDecimal>> oneSma = List.of(smaBar("1500000"));

    assertFalse(rule.evaluate(contextWith(List.of(), oneSma)).sufficientData());
    assertFalse(rule.evaluate(contextWith(oneCandle, List.of())).sufficientData());

    DailyCandleSnapshot nullOpen =
        new DailyCandleSnapshot(
            null, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.valueOf(2000));
    DailyCandleSnapshot nullClose =
        new DailyCandleSnapshot(
            BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE, null, BigDecimal.valueOf(2000));
    DailyCandleSnapshot nullVol =
        new DailyCandleSnapshot(
            BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.TEN, null);

    assertFalse(rule.evaluate(contextWith(List.of(nullOpen), oneSma)).sufficientData());
    assertFalse(rule.evaluate(contextWith(List.of(nullClose), oneSma)).sufficientData());
    assertFalse(rule.evaluate(contextWith(List.of(nullVol), oneSma)).sufficientData());
    assertFalse(rule.evaluate(contextWith(oneCandle, List.of(Map.of()))).sufficientData());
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
        List.of(),
        null,
        DEFAULT_BANDS);
  }

  private DailyCandleSnapshot candle(String open, String close, String volume) {
    BigDecimal openPrice = new BigDecimal(open);
    BigDecimal closePrice = new BigDecimal(close);
    return new DailyCandleSnapshot(
        openPrice,
        openPrice.max(closePrice),
        openPrice.min(closePrice),
        closePrice,
        new BigDecimal(volume));
  }

  private Map<String, BigDecimal> smaBar(String value) {
    return Map.of(IndicatorValueKey.VALUE.getValue(), new BigDecimal(value));
  }
}
