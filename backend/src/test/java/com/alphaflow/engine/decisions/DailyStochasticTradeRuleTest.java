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
    assertEquals(TradeRuleCondition.STOCHASTIC_POSITIVE_CROSSOVER.name(), result.condition());
    assertEquals(new BigDecimal("50"), result.values().get(TradeRuleValueKey.K.getValue()));
    assertEquals(new BigDecimal("46"), result.values().get(TradeRuleValueKey.D.getValue()));
    assertEquals(new BigDecimal("40"), result.values().get(TradeRuleValueKey.PREV_K.getValue()));
    assertEquals(new BigDecimal("45"), result.values().get(TradeRuleValueKey.PREV_D.getValue()));
  }

  @Test
  void testPositiveCrossoverAtOrAboveUpperBandReturnsOverbought() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("79", "79"), bar("80", "79")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_OVERBOUGHT.name(), result.condition());
  }

  @Test
  void testNegativeCrossoverAboveLowerBandReturnsSell() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("60", "55"), bar("50", "54")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_NEGATIVE_CROSSOVER.name(), result.condition());
  }

  @Test
  void testNegativeCrossoverAtOrBelowLowerBandReturnsOversold() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("21", "21"), bar("20", "21")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.HOLD, result.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_OVERSOLD.name(), result.condition());
  }

  @Test
  void testOngoingBullishAndBearishStatesAndFlat() {
    TradeRuleResult bullish = rule.evaluate(contextWith(bar("55", "45"), bar("60", "50")));
    assertEquals(TradeAction.BUY, bullish.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_BULLISH.name(), bullish.condition());

    TradeRuleResult bearish = rule.evaluate(contextWith(bar("40", "50"), bar("42", "48")));
    assertEquals(TradeAction.SELL, bearish.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_BEARISH.name(), bearish.condition());

    TradeRuleResult flat = rule.evaluate(contextWith(bar("40", "50"), bar("50", "50")));
    assertEquals(TradeAction.HOLD, flat.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_FLAT.name(), flat.condition());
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

    String fastKey = IndicatorValueKey.K.getValue();
    String slowKey = IndicatorValueKey.D.getValue();
    assertFalse(
        rule.evaluate(contextWith(Map.of(fastKey, BigDecimal.TEN), bar("50", "45")))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(Map.of(slowKey, BigDecimal.TEN), bar("50", "45")))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("50", "45"), Map.of(fastKey, BigDecimal.TEN)))
            .sufficientData());
    assertFalse(
        rule.evaluate(contextWith(bar("50", "45"), Map.of(slowKey, BigDecimal.TEN)))
            .sufficientData());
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

  private Map<String, BigDecimal> bar(String fastVal, String slowVal) {
    return Map.of(
        IndicatorValueKey.K.getValue(),
        new BigDecimal(fastVal),
        IndicatorValueKey.D.getValue(),
        new BigDecimal(slowVal));
  }
}
