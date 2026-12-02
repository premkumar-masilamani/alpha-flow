package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

class DailyRsiTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final BigDecimal STOCH_UPPER = new BigDecimal("80");
  private static final BigDecimal STOCH_LOWER = new BigDecimal("20");
  private static final BigDecimal RSI_UPPER = new BigDecimal("70");
  private static final BigDecimal RSI_LOWER = new BigDecimal("30");

  private final DailyRsiTradeRule rule = new DailyRsiTradeRule();

  @Test
  void testRuleName() {
    assertEquals(DailyRsiTradeRule.RULE_NAME, rule.getRuleName());
  }

  @Test
  void testUptickBelowUpperBandReturnsBuy() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("50"), bar("55")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.RSI_UPTICK.name(), result.condition());
    assertEquals(new BigDecimal("55"), result.values().get(TradeRuleValueKey.RSI.getValue()));
    assertEquals(new BigDecimal("50"), result.values().get(TradeRuleValueKey.PREV_RSI.getValue()));
  }

  @Test
  void testUptickAtOrAboveUpperBandReturnsOverbought() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("68"), bar("70")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(TradeRuleCondition.RSI_OVERBOUGHT.name(), result.condition());
  }

  @Test
  void testDowntickAboveLowerBandReturnsSell() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("55"), bar("50")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.RSI_DOWNTICK.name(), result.condition());
  }

  @Test
  void testDowntickAtOrBelowLowerBandReturnsOversold() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("32"), bar("30")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(TradeRuleCondition.RSI_OVERSOLD.name(), result.condition());
  }

  @Test
  void testFlatRsiReturnsHold() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("50"), bar("50")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(TradeRuleCondition.RSI_FLAT.name(), result.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    TradeDecisionContext tooFew =
        new TradeDecisionContext(
            EVAL_DATE,
            List.of(),
            List.of(),
            List.of(bar("50")),
            STOCH_UPPER,
            STOCH_LOWER,
            RSI_UPPER,
            RSI_LOWER);
    assertFalse(rule.evaluate(tooFew).sufficientData());

    assertFalse(rule.evaluate(contextWith(Map.of(), bar("50"))).sufficientData());
    assertFalse(rule.evaluate(contextWith(bar("50"), Map.of())).sufficientData());
  }

  private TradeDecisionContext contextWith(
      Map<String, BigDecimal> previous, Map<String, BigDecimal> current) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(),
        List.of(),
        List.of(previous, current),
        STOCH_UPPER,
        STOCH_LOWER,
        RSI_UPPER,
        RSI_LOWER);
  }

  private Map<String, BigDecimal> bar(String value) {
    return Map.of(IndicatorValueKey.VALUE.getValue(), new BigDecimal(value));
  }
}
