package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.common.enums.TradeRuleCategory;
import com.alphaflow.engine.decisions.traderules.TradeRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Aggregates pluggable {@link TradeRule} evaluations into a consensus decision and conviction tier.
 *
 * <ul>
 *   <li><b>Signal rules ({@link TradeRuleCategory#SIGNAL}):</b> Strict Consensus — {@code BUY} iff
 *       all signal rules return {@code BUY}, {@code SELL} iff all return {@code SELL}, and {@code
 *       HOLD} otherwise.
 *   <li><b>Confirmation rules ({@link TradeRuleCategory#CONFIRMATION}):</b> Size conviction without
 *       vetoing — {@link TradeConviction#HIGH} when all confirmation rules agree with the actionable
 *       decision, {@link TradeConviction#CAUTIOUS} otherwise, and {@code null} for {@code HOLD}.
 * </ul>
 */
@Component
public class TradeDecisionEvaluator {

  private final List<TradeRule> rules;

  public TradeDecisionEvaluator(List<TradeRule> rules) {
    if (rules != null
        && rules.stream().anyMatch(rule -> rule.getCategory() == TradeRuleCategory.SIGNAL)) {
      this.rules = List.copyOf(rules);
    } else {
      throw new IllegalArgumentException("At least one SIGNAL TradeRule must be registered");
    }
  }

  public Optional<TradeDecisionEvaluation> evaluate(TradeDecisionContext context) {
    List<TradeRuleResult> allResults = new ArrayList<>(rules.size());
    List<TradeRuleResult> signalResults = new ArrayList<>(rules.size());
    List<TradeRuleResult> confirmationResults = new ArrayList<>();

    for (TradeRule rule : rules) {
      TradeRuleResult result = rule.evaluate(context);
      if (result.sufficientData()) {
        allResults.add(result);
        if (rule.getCategory() == TradeRuleCategory.CONFIRMATION) {
          confirmationResults.add(result);
        } else {
          signalResults.add(result);
        }
      } else {
        return Optional.empty();
      }
    }

    boolean allBuy = signalResults.stream().allMatch(result -> result.action() == TradeAction.BUY);
    boolean allSell =
        signalResults.stream().allMatch(result -> result.action() == TradeAction.SELL);

    TradeAction decision;
    if (allBuy) {
      decision = TradeAction.BUY;
    } else if (allSell) {
      decision = TradeAction.SELL;
    } else {
      decision = TradeAction.HOLD;
    }

    TradeConviction conviction = resolveConviction(decision, confirmationResults);
    return Optional.of(new TradeDecisionEvaluation(decision, conviction, allResults));
  }

  private TradeConviction resolveConviction(
      TradeAction decision, List<TradeRuleResult> confirmationResults) {
    if (decision == TradeAction.HOLD) {
      return null;
    } else {
      List<TradeRuleResult> applicableConfirmations =
          confirmationResults.stream().filter(result -> result.action() != null).toList();
      if (applicableConfirmations.isEmpty()) {
        return null;
      } else {
        boolean confirmed =
            applicableConfirmations.stream().allMatch(result -> result.action() == decision);
        return confirmed ? TradeConviction.HIGH : TradeConviction.CAUTIOUS;
      }
    }
  }
}
