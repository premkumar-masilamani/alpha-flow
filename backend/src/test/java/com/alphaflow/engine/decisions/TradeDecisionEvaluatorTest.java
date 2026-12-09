package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.common.enums.TradeRuleCategory;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.engine.decisions.traderules.TradeRule;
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
          List.of(),
          null,
          new OscillatorBands(
              new BigDecimal("80"),
              new BigDecimal("20"),
              new BigDecimal("70"),
              new BigDecimal("30")));

  @Test
  void testConstructorRejectsNullEmptyOrConfirmationOnlyRules() {
    assertThrows(IllegalArgumentException.class, () -> new TradeDecisionEvaluator(null));
    assertThrows(IllegalArgumentException.class, () -> new TradeDecisionEvaluator(List.of()));

    TradeRule confirmationOnly =
        stubRule(TradeRuleCategory.CONFIRMATION, TradeRuleResult.hold("VOL", Map.of()));
    assertThrows(
        IllegalArgumentException.class,
        () -> new TradeDecisionEvaluator(List.of(confirmationOnly)));
  }

  @Test
  void testStrictConsensusBuyWithHighAndCautiousConviction() {
    TradeRule firstSignal =
        stubRule(
            TradeRuleCategory.SIGNAL,
            TradeRuleResult.signal(
                "R1", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, Map.of()));
    TradeRule secondSignal =
        stubRule(
            TradeRuleCategory.SIGNAL,
            TradeRuleResult.signal("R2", TradeAction.BUY, TradeRuleCondition.RSI_UPTICK, Map.of()));
    TradeRule confirmingVolume =
        stubRule(
            TradeRuleCategory.CONFIRMATION,
            TradeRuleResult.signal(
                "VOL", TradeAction.BUY, TradeRuleCondition.VOLUME_GREEN_HEAVY, Map.of()));

    TradeDecisionEvaluator highEvaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal, confirmingVolume));
    Optional<TradeDecisionEvaluation> highEval = highEvaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(highEval.isPresent());
    assertEquals(TradeAction.BUY, highEval.get().decision());
    assertEquals(TradeConviction.HIGH, highEval.get().conviction());
    assertEquals(3, highEval.get().ruleResults().size());

    // Volume HOLD does not veto BUY — downgrades conviction to CAUTIOUS (1% risk)
    TradeRule lightVolume =
        stubRule(TradeRuleCategory.CONFIRMATION, TradeRuleResult.hold("VOL", Map.of()));
    TradeDecisionEvaluator cautiousEvaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal, lightVolume));
    Optional<TradeDecisionEvaluation> cautiousEval = cautiousEvaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(cautiousEval.isPresent());
    assertEquals(TradeAction.BUY, cautiousEval.get().decision());
    assertEquals(TradeConviction.CAUTIOUS, cautiousEval.get().conviction());

    // Not-applicable volume (e.g. index with zero volume) -> conviction is null (not applicable)
    TradeRule naVolume =
        stubRule(TradeRuleCategory.CONFIRMATION, TradeRuleResult.notApplicable("VOL", Map.of()));
    TradeDecisionEvaluator naEvaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal, naVolume));
    Optional<TradeDecisionEvaluation> naEval = naEvaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(naEval.isPresent());
    assertEquals(TradeAction.BUY, naEval.get().decision());
    assertNull(naEval.get().conviction());
  }

  @Test
  void testStrictConsensusSellWithHighAndCautiousConviction() {
    TradeRule firstSignal =
        stubRule(
            TradeRuleCategory.SIGNAL,
            TradeRuleResult.signal(
                "R1", TradeAction.SELL, TradeRuleCondition.MACD_DOWNTICK, Map.of()));
    TradeRule secondSignal =
        stubRule(
            TradeRuleCategory.SIGNAL,
            TradeRuleResult.signal(
                "R2", TradeAction.SELL, TradeRuleCondition.RSI_DOWNTICK, Map.of()));
    TradeRule confirmingVolume =
        stubRule(
            TradeRuleCategory.CONFIRMATION,
            TradeRuleResult.signal(
                "VOL", TradeAction.SELL, TradeRuleCondition.VOLUME_RED_HEAVY, Map.of()));

    TradeDecisionEvaluator evaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal, confirmingVolume));
    Optional<TradeDecisionEvaluation> evaluation = evaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(evaluation.isPresent());
    assertEquals(TradeAction.SELL, evaluation.get().decision());
    assertEquals(TradeConviction.HIGH, evaluation.get().conviction());

    TradeRule nonConfirmingVolume =
        stubRule(TradeRuleCategory.CONFIRMATION, TradeRuleResult.hold("VOL", Map.of()));
    TradeDecisionEvaluator cautiousEvaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal, nonConfirmingVolume));
    Optional<TradeDecisionEvaluation> cautious = cautiousEvaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(cautious.isPresent());
    assertEquals(TradeAction.SELL, cautious.get().decision());
    assertEquals(TradeConviction.CAUTIOUS, cautious.get().conviction());
  }

  @Test
  void testStrictConsensusHoldHasNullConviction() {
    TradeRule firstSignal =
        stubRule(
            TradeRuleCategory.SIGNAL,
            TradeRuleResult.signal(
                "R1", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, Map.of()));
    TradeRule secondSignal =
        stubRule(TradeRuleCategory.SIGNAL, TradeRuleResult.hold("R2", Map.of()));
    TradeDecisionEvaluator evaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal));

    Optional<TradeDecisionEvaluation> evaluation = evaluator.evaluate(EMPTY_CONTEXT);
    assertTrue(evaluation.isPresent());
    assertEquals(TradeAction.HOLD, evaluation.get().decision());
    assertNull(evaluation.get().conviction());
  }

  @Test
  void testReturnsEmptyWhenAnyRuleHasInsufficientData() {
    TradeRule firstSignal =
        stubRule(
            TradeRuleCategory.SIGNAL,
            TradeRuleResult.signal(
                "R1", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK, Map.of()));
    TradeRule secondSignal = stubRule(TradeRuleCategory.SIGNAL, TradeRuleResult.insufficient("R2"));
    TradeDecisionEvaluator evaluator =
        new TradeDecisionEvaluator(List.of(firstSignal, secondSignal));

    assertTrue(evaluator.evaluate(EMPTY_CONTEXT).isEmpty());
  }

  private TradeRule stubRule(TradeRuleCategory category, TradeRuleResult result) {
    TradeRule rule = mock(TradeRule.class);
    when(rule.getCategory()).thenReturn(category);
    when(rule.evaluate(EMPTY_CONTEXT)).thenReturn(result);
    return rule;
  }
}
