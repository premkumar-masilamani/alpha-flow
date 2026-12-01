package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.common.enums.TradeAction;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DailyStochasticTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final BigDecimal STOCH_UPPER = new BigDecimal("80");
  private static final BigDecimal STOCH_LOWER = new BigDecimal("20");
  private static final BigDecimal RSI_UPPER = new BigDecimal("70");
  private static final BigDecimal RSI_LOWER = new BigDecimal("30");

  private final DailyStochasticTradeRule rule = new DailyStochasticTradeRule();

  @Test
  void testRuleName() {
    assertEquals(DailyStochasticTradeRule.RULE_NAME, rule.getRuleName());
  }

  @Test
  void testPositiveCrossoverBelowUpperBandReturnsBuy() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("40", "45"), bar("50", "46")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(DailyStochasticTradeRule.CONDITION_POSITIVE_CROSSOVER, result.condition());
    assertEquals(new BigDecimal("50"), result.values().get("k"));
    assertEquals(new BigDecimal("46"), result.values().get("d"));
    assertEquals(new BigDecimal("40"), result.values().get("prevK"));
    assertEquals(new BigDecimal("45"), result.values().get("prevD"));
  }

  @Test
  void testPositiveCrossoverAtOrAboveUpperBandIsFiltered() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("79", "79"), bar("80", "79")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(DailyStochasticTradeRule.CONDITION_OVERBOUGHT_FILTERED, result.condition());
  }

  @Test
  void testNegativeCrossoverAboveLowerBandReturnsSell() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("60", "55"), bar("50", "54")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(DailyStochasticTradeRule.CONDITION_NEGATIVE_CROSSOVER, result.condition());
  }

  @Test
  void testNegativeCrossoverAtOrBelowLowerBandIsFiltered() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("21", "21"), bar("20", "21")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(DailyStochasticTradeRule.CONDITION_OVERSOLD_FILTERED, result.condition());
  }

  @Test
  void testNoCrossoverReturnsHold() {
    TradeRuleResult stillAbove = rule.evaluate(contextWith(bar("55", "45"), bar("60", "50")));
    assertEquals(TradeAction.HOLD, stillAbove.action());
    assertEquals(DailyStochasticTradeRule.CONDITION_NO_CROSSOVER, stillAbove.condition());

    TradeRuleResult stillBelow = rule.evaluate(contextWith(bar("40", "50"), bar("42", "48")));
    assertEquals(TradeAction.HOLD, stillBelow.action());
    assertEquals(DailyStochasticTradeRule.CONDITION_NO_CROSSOVER, stillBelow.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    TradeDecisionContext tooFew =
        new TradeDecisionContext(
            EVAL_DATE,
            List.of(),
            List.of(bar("50", "45")),
            List.of(),
            STOCH_UPPER,
            STOCH_LOWER,
            RSI_UPPER,
            RSI_LOWER);
    assertFalse(rule.evaluate(tooFew).sufficientData());

    assertFalse(
        rule.evaluate(contextWith(Map.of("k", BigDecimal.TEN), bar("50", "45"))).sufficientData());
    assertFalse(
        rule.evaluate(contextWith(Map.of("d", BigDecimal.TEN), bar("50", "45"))).sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("50", "45"), Map.of("k", BigDecimal.TEN))).sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("50", "45"), Map.of("d", BigDecimal.TEN))).sufficientData());
  }

  private TradeDecisionContext contextWith(
      Map<String, BigDecimal> previous, Map<String, BigDecimal> current) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(),
        List.of(previous, current),
        List.of(),
        STOCH_UPPER,
        STOCH_LOWER,
        RSI_UPPER,
        RSI_LOWER);
  }

  private Map<String, BigDecimal> bar(String k, String d) {
    return Map.of("k", new BigDecimal(k), "d", new BigDecimal(d));
  }
}
