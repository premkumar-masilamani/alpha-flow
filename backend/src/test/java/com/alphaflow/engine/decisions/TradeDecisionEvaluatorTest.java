package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TradeDecisionEvaluatorTest {

  private static final TradeDecisionContext EMPTY_CONTEXT =
      new TradeDecisionContext(
          LocalDate.of(2026, 11, 27),
          List.of(),
          List.of(),
          List.of(),
          EmaSeriesWindow.empty(),
          List.of(),
          List.of(),
          new OscillatorBands(
              new BigDecimal("80"),
              new BigDecimal("20"),
              new BigDecimal("70"),
              new BigDecimal("30")));

  @Test
  void testConstructorRejectsNullOrEmptyRules() {
    assertThrows(IllegalArgumentException.class, () -> new TradeDecisionEvaluator(null));
    assertThrows(IllegalArgumentException.class, () -> new TradeDecisionEvaluator(List.of()));
  }

  @Test
  void testStrictConsensusBuyWhenAllRulesBuy() {
    TradeRule firstRule =
        stubRule(
            "R1",
            TradeRuleResult.signal(
                "R1", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, Map.of()));
    TradeRule secondRule =
        stubRule(
            "R2",
            TradeRuleResult.signal(
                "R2", TradeAction.BUY, TradeRuleCondition.RSI_UPTICK, Map.of()));
    TradeDecisionEvaluator evaluator = new TradeDecisionEvaluator(List.of(firstRule, secondRule));

    Optional<TradeDecisionEvaluation> evaluation = evaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(evaluation.isPresent());
    assertEquals(TradeAction.BUY, evaluation.get().decision());
    assertEquals(2, evaluation.get().ruleResults().size());
  }

  @Test
  void testStrictConsensusSellWhenAllRulesSell() {
    TradeRule firstRule =
        stubRule(
            "R1",
            TradeRuleResult.signal(
                "R1", TradeAction.SELL, TradeRuleCondition.MACD_DOWNTICK, Map.of()));
    TradeRule secondRule =
        stubRule(
            "R2",
            TradeRuleResult.signal(
                "R2", TradeAction.SELL, TradeRuleCondition.RSI_DOWNTICK, Map.of()));
    TradeDecisionEvaluator evaluator = new TradeDecisionEvaluator(List.of(firstRule, secondRule));

    Optional<TradeDecisionEvaluation> evaluation = evaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(evaluation.isPresent());
    assertEquals(TradeAction.SELL, evaluation.get().decision());
  }

  @Test
  void testStrictConsensusHoldWhenRulesDisagree() {
    TradeRule firstRule =
        stubRule(
            "R1",
            TradeRuleResult.signal(
                "R1", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, Map.of()));
    TradeRule secondRule = stubRule("R2", TradeRuleResult.hold("R2", Map.of()));
    TradeDecisionEvaluator evaluator = new TradeDecisionEvaluator(List.of(firstRule, secondRule));

    Optional<TradeDecisionEvaluation> evaluation = evaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(evaluation.isPresent());
    assertEquals(TradeAction.HOLD, evaluation.get().decision());
  }

  @Test
  void testReturnsEmptyWhenAnyRuleHasInsufficientData() {
    TradeRule firstRule =
        stubRule(
            "R1",
            TradeRuleResult.signal(
                "R1", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, Map.of()));
    TradeRule secondRule = stubRule("R2", TradeRuleResult.insufficient("R2"));
    TradeDecisionEvaluator evaluator = new TradeDecisionEvaluator(List.of(firstRule, secondRule));

    assertTrue(evaluator.evaluate(EMPTY_CONTEXT).isEmpty());
  }

  private TradeRule stubRule(String name, TradeRuleResult result) {
    TradeRule rule = mock(TradeRule.class);
    when(rule.getRuleName()).thenReturn(name);
    when(rule.evaluate(EMPTY_CONTEXT)).thenReturn(result);
    return rule;
  }
}
