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

class WeeklyMacdTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private final WeeklyMacdTradeRule rule = new WeeklyMacdTradeRule();

  @Test
  void testRuleName() {
    assertEquals(WeeklyMacdTradeRule.RULE_NAME, rule.getRuleName());
  }

  @Test
  void testPositiveCrossoverReturnsBuy() {
    TradeDecisionContext context =
        contextWith(bar("1.0", "1.5"), bar("1.2", "1.2"), bar("1.5", "1.3"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.MACD_POSITIVE_CROSSOVER.name(), result.condition());
    assertEquals(new BigDecimal("1.5"), result.values().get(TradeRuleValueKey.MACD.getValue()));
    assertEquals(new BigDecimal("1.3"), result.values().get(TradeRuleValueKey.SIGNAL.getValue()));
    assertEquals(
        new BigDecimal("1.2"), result.values().get(TradeRuleValueKey.PREV_MACD.getValue()));
    assertEquals(
        new BigDecimal("1.2"), result.values().get(TradeRuleValueKey.PREV_SIGNAL.getValue()));
  }

  @Test
  void testNegativeCrossoverReturnsSell() {
    TradeDecisionContext context =
        contextWith(bar("2.0", "1.5"), bar("1.5", "1.5"), bar("1.2", "1.4"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.MACD_NEGATIVE_CROSSOVER.name(), result.condition());
  }

  @Test
  void testUptickWithoutCrossoverReturnsBuy() {
    TradeDecisionContext context =
        contextWith(bar("2.0", "1.0"), bar("2.2", "1.2"), bar("2.5", "1.3"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.MACD_UPTICK.name(), result.condition());
  }

  @Test
  void testDowntickWithoutCrossoverReturnsSell() {
    TradeDecisionContext context =
        contextWith(bar("1.0", "2.0"), bar("0.8", "1.9"), bar("0.5", "1.8"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.MACD_DOWNTICK.name(), result.condition());
  }

  @Test
  void testFlatAfterDownReturnsBuy() {
    TradeDecisionContext context =
        contextWith(bar("2.5", "1.0"), bar("2.0", "1.0"), bar("2.0", "1.0"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.MACD_FLAT_AFTER_DOWN.name(), result.condition());
  }

  @Test
  void testFlatAfterUpReturnsSell() {
    TradeDecisionContext context =
        contextWith(bar("1.5", "1.0"), bar("2.0", "1.0"), bar("2.0", "1.0"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.MACD_FLAT_AFTER_UP.name(), result.condition());
  }

  @Test
  void testFlatAfterFlatReturnsHold() {
    TradeDecisionContext context =
        contextWith(bar("2.0", "1.0"), bar("2.0", "1.0"), bar("2.0", "1.0"));
    TradeRuleResult result = rule.evaluate(context);
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(TradeRuleCondition.MACD_FLAT.name(), result.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    TradeDecisionContext tooFew =
        new TradeDecisionContext(
            EVAL_DATE,
            List.of(bar("1.0", "1.0"), bar("1.2", "1.1")),
            List.of(),
            List.of(),
            new BigDecimal("80"),
            new BigDecimal("20"),
            new BigDecimal("70"),
            new BigDecimal("30"));
    assertFalse(rule.evaluate(tooFew).sufficientData());

    String signalKey = IndicatorValueKey.SIGNAL.getValue();
    assertFalse(
        rule.evaluate(contextWith(Map.of(signalKey, BigDecimal.ONE), bar("1.0", "1.0"), bar("1.2", "1.0")))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("1.0", "1.0"), Map.of(signalKey, BigDecimal.ONE), bar("1.2", "1.0")))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("1.0", "1.0"), bar("1.2", "1.0"), Map.of(signalKey, BigDecimal.ONE)))
            .sufficientData());
    String macdKey = IndicatorValueKey.MACD.getValue();
    assertFalse(
        rule.evaluate(contextWith(bar("1.0", "1.0"), Map.of(macdKey, BigDecimal.ONE), bar("1.2", "1.0")))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("1.0", "1.0"), bar("1.2", "1.0"), Map.of(macdKey, BigDecimal.ONE)))
            .sufficientData());
  }

  private TradeDecisionContext contextWith(
      Map<String, BigDecimal> prior,
      Map<String, BigDecimal> previous,
      Map<String, BigDecimal> current) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(prior, previous, current),
        List.of(),
        List.of(),
        new BigDecimal("80"),
        new BigDecimal("20"),
        new BigDecimal("70"),
        new BigDecimal("30"));
  }

  private Map<String, BigDecimal> bar(String macd, String signal) {
    return Map.of(
        IndicatorValueKey.MACD.getValue(),
        new BigDecimal(macd),
        IndicatorValueKey.SIGNAL.getValue(),
        new BigDecimal(signal));
  }
}
