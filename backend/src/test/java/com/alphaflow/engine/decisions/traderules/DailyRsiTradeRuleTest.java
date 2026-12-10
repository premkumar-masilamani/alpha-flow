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

class DailyRsiTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final OscillatorBands DEFAULT_BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));

  private final DailyRsiTradeRule rule = new DailyRsiTradeRule();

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
  void testDowntickAboveLowerBandReturnsSell() {
    TradeRuleResult result = rule.evaluate(contextWith(bar("55"), bar("50")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.RSI_DOWNTICK.name(), result.condition());
  }

  @Test
  void testOverboughtOversoldAndFlatReturnHoldWithExpectedCondition() {
    TradeRuleResult overbought = rule.evaluate(contextWith(bar("68"), bar("70")));
    assertTrue(overbought.sufficientData());
    assertEquals(TradeAction.HOLD, overbought.action());
    assertEquals(TradeRuleCondition.RSI_OVERBOUGHT.name(), overbought.condition());

    TradeRuleResult oversold = rule.evaluate(contextWith(bar("32"), bar("30")));
    assertTrue(oversold.sufficientData());
    assertEquals(TradeAction.HOLD, oversold.action());
    assertEquals(TradeRuleCondition.RSI_OVERSOLD.name(), oversold.condition());

    TradeRuleResult flat = rule.evaluate(contextWith(bar("50"), bar("50")));
    assertTrue(flat.sufficientData());
    assertEquals(TradeAction.HOLD, flat.action());
    assertNull(flat.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    TradeDecisionContext tooFew =
        new TradeDecisionContext(
            EVAL_DATE,
            List.of(),
            List.of(),
            List.of(bar("50")),
            EmaSeriesWindow.empty(),
            List.of(),
            List.of(),
            List.of(),
            null,
            DEFAULT_BANDS);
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
        EmaSeriesWindow.empty(),
        List.of(),
        List.of(),
        List.of(),
        null,
        DEFAULT_BANDS);
  }

  private Map<String, BigDecimal> bar(String value) {
    return Map.of(IndicatorValueKey.VALUE.getValue(), new BigDecimal(value));
  }
}
