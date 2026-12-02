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

class DailyEmaAlignmentTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final OscillatorBands DEFAULT_BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));

  private final DailyEmaAlignmentTradeRule rule = new DailyEmaAlignmentTradeRule();

  @Test
  void testRuleName() {
    assertEquals(DailyEmaAlignmentTradeRule.RULE_NAME, rule.getRuleName());
  }

  @Test
  void testBullishAlignmentReturnsBuy() {
    TradeDecisionContext context =
        contextWith(
            List.of(bar("108"), bar("110")),
            List.of(bar("104"), bar("105")),
            List.of(bar("99"), bar("100")));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.EMA_BULLISH_ALIGNMENT.name(), result.condition());
    assertEquals(new BigDecimal("110"), result.values().get(TradeRuleValueKey.EMA_FAST.getValue()));
    assertEquals(
        new BigDecimal("108"), result.values().get(TradeRuleValueKey.PREV_EMA_FAST.getValue()));
    assertEquals(
        new BigDecimal("105"), result.values().get(TradeRuleValueKey.EMA_MEDIUM.getValue()));
    assertEquals(
        new BigDecimal("104"), result.values().get(TradeRuleValueKey.PREV_EMA_MEDIUM.getValue()));
    assertEquals(new BigDecimal("100"), result.values().get(TradeRuleValueKey.EMA_SLOW.getValue()));
    assertEquals(
        new BigDecimal("99"), result.values().get(TradeRuleValueKey.PREV_EMA_SLOW.getValue()));
  }

  @Test
  void testBearishAlignmentReturnsSell() {
    TradeDecisionContext context =
        contextWith(
            List.of(bar("92"), bar("90")),
            List.of(bar("96"), bar("95")),
            List.of(bar("101"), bar("100")));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.EMA_BEARISH_ALIGNMENT.name(), result.condition());
  }

  @Test
  void testMixedOrEqualEmasReturnDefaultHoldWithNullCondition() {
    // fast > medium, but medium <= slow
    TradeRuleResult mixedBull =
        rule.evaluate(
            contextWith(
                List.of(bar("108"), bar("110")),
                List.of(bar("104"), bar("105")),
                List.of(bar("105"), bar("105"))));
    assertTrue(mixedBull.sufficientData());
    assertEquals(TradeAction.HOLD, mixedBull.action());
    assertNull(mixedBull.condition());

    // fast < medium, but medium >= slow
    TradeRuleResult mixedBear =
        rule.evaluate(
            contextWith(
                List.of(bar("92"), bar("90")),
                List.of(bar("96"), bar("95")),
                List.of(bar("95"), bar("95"))));
    assertTrue(mixedBear.sufficientData());
    assertEquals(TradeAction.HOLD, mixedBear.action());
    assertNull(mixedBear.condition());

    // fast == medium
    TradeRuleResult equalFastMed =
        rule.evaluate(
            contextWith(
                List.of(bar("100"), bar("100")),
                List.of(bar("100"), bar("100")),
                List.of(bar("95"), bar("95"))));
    assertTrue(equalFastMed.sufficientData());
    assertEquals(TradeAction.HOLD, equalFastMed.action());
    assertNull(equalFastMed.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    List<Map<String, BigDecimal>> twoBars = List.of(bar("100"), bar("101"));
    List<Map<String, BigDecimal>> oneBar = List.of(bar("100"));

    assertFalse(rule.evaluate(contextWith(oneBar, twoBars, twoBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(twoBars, oneBar, twoBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(twoBars, twoBars, oneBar)).sufficientData());

    List<Map<String, BigDecimal>> missingCurrent = List.of(bar("100"), Map.of());
    List<Map<String, BigDecimal>> missingPrevious = List.of(Map.of(), bar("100"));

    assertFalse(rule.evaluate(contextWith(missingCurrent, twoBars, twoBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(missingPrevious, twoBars, twoBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(twoBars, missingCurrent, twoBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(twoBars, missingPrevious, twoBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(twoBars, twoBars, missingCurrent)).sufficientData());
    assertFalse(rule.evaluate(contextWith(twoBars, twoBars, missingPrevious)).sufficientData());
  }

  private TradeDecisionContext contextWith(
      List<Map<String, BigDecimal>> fastBars,
      List<Map<String, BigDecimal>> mediumBars,
      List<Map<String, BigDecimal>> slowBars) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(),
        List.of(),
        List.of(),
        new EmaSeriesWindow(fastBars, mediumBars, slowBars),
        List.of(),
        List.of(),
        DEFAULT_BANDS);
  }

  private Map<String, BigDecimal> bar(String value) {
    return Map.of(IndicatorValueKey.VALUE.getValue(), new BigDecimal(value));
  }
}
