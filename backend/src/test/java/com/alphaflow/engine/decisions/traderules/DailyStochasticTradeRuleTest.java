package com.alphaflow.engine.decisions.traderules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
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

class DailyStochasticTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final OscillatorBands DEFAULT_BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));

  private final DailyStochasticTradeRule rule = new DailyStochasticTradeRule();

  @Test
  void testPositiveCrossoverStateBelowUpperBandReturnsBuy() {
    TradeRuleResult crossing = rule.evaluate(contextWith(bar("40", "45"), bar("50", "46")));
    assertTrue(crossing.sufficientData());
    assertEquals(TradeAction.BUY, crossing.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_POSITIVE_CROSSOVER.name(), crossing.condition());
    assertEquals(new BigDecimal("50"), crossing.values().get(TradeRuleValueKey.K.getValue()));
    assertEquals(new BigDecimal("46"), crossing.values().get(TradeRuleValueKey.D.getValue()));
    assertEquals(new BigDecimal("40"), crossing.values().get(TradeRuleValueKey.PREV_K.getValue()));
    assertEquals(new BigDecimal("45"), crossing.values().get(TradeRuleValueKey.PREV_D.getValue()));

    TradeRuleResult ongoing = rule.evaluate(contextWith(bar("55", "45"), bar("60", "50")));
    assertEquals(TradeAction.BUY, ongoing.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_POSITIVE_CROSSOVER.name(), ongoing.condition());
  }

  @Test
  void testNegativeCrossoverStateAboveLowerBandReturnsSell() {
    TradeRuleResult crossing = rule.evaluate(contextWith(bar("60", "55"), bar("50", "54")));
    assertTrue(crossing.sufficientData());
    assertEquals(TradeAction.SELL, crossing.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_NEGATIVE_CROSSOVER.name(), crossing.condition());

    TradeRuleResult ongoing = rule.evaluate(contextWith(bar("40", "50"), bar("42", "48")));
    assertEquals(TradeAction.SELL, ongoing.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_NEGATIVE_CROSSOVER.name(), ongoing.condition());
  }

  @Test
  void testOverboughtOversoldAndEqualReturnHoldWithExpectedCondition() {
    TradeRuleResult overbought = rule.evaluate(contextWith(bar("79", "79"), bar("80", "79")));
    assertTrue(overbought.sufficientData());
    assertEquals(TradeAction.HOLD, overbought.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_OVERBOUGHT.name(), overbought.condition());

    TradeRuleResult oversold = rule.evaluate(contextWith(bar("21", "21"), bar("20", "21")));
    assertTrue(oversold.sufficientData());
    assertEquals(TradeAction.HOLD, oversold.action());
    assertEquals(TradeRuleCondition.STOCHASTIC_OVERSOLD.name(), oversold.condition());

    TradeRuleResult equal = rule.evaluate(contextWith(bar("40", "50"), bar("50", "50")));
    assertTrue(equal.sufficientData());
    assertEquals(TradeAction.HOLD, equal.action());
    assertNull(equal.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    TradeDecisionContext tooFew =
        new TradeDecisionContext(
            EVAL_DATE,
            List.of(),
            List.of(bar("50", "45")),
            List.of(),
            EmaSeriesWindow.empty(),
            List.of(),
            List.of(),
            List.of(),
            null,
            DEFAULT_BANDS);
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
        EmaSeriesWindow.empty(),
        List.of(),
        List.of(),
        List.of(),
        null,
        DEFAULT_BANDS);
  }

  private Map<String, BigDecimal> bar(String fastVal, String slowVal) {
    return Map.of(
        IndicatorValueKey.K.getValue(),
        new BigDecimal(fastVal),
        IndicatorValueKey.D.getValue(),
        new BigDecimal(slowVal));
  }
}
