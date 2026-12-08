package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.engine.decisions.traderules.TradeRule;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Aggregates pluggable {@link TradeRule} evaluations using Strict Consensus: returns {@code BUY}
 * iff all rules signal {@code BUY}, {@code SELL} iff all rules signal {@code SELL}, and {@code
 * HOLD} otherwise. Returns {@link Optional#empty()} if any rule lacks sufficient indicator history.
 */
@Component
public class TradeDecisionEvaluator {

  private final List<TradeRule> rules;

  public TradeDecisionEvaluator(List<TradeRule> rules) {
    if (rules != null && !rules.isEmpty()) {
      this.rules = List.copyOf(rules);
    } else {
      throw new IllegalArgumentException("At least one TradeRule must be registered");
    }
  }

  public Optional<TradeDecisionEvaluation> evaluate(TradeDecisionContext context) {
    List<TradeRuleResult> results = new ArrayList<>(rules.size());
    for (TradeRule rule : rules) {
      TradeRuleResult result = rule.evaluate(context);
      if (result.sufficientData()) {
        results.add(result);
      } else {
        return Optional.empty();
      }
    }

    boolean allBuy = results.stream().allMatch(result -> result.action() == TradeAction.BUY);
    boolean allSell = results.stream().allMatch(result -> result.action() == TradeAction.SELL);

    TradeAction decision;
    if (allBuy) {
      decision = TradeAction.BUY;
    } else if (allSell) {
      decision = TradeAction.SELL;
    } else {
      decision = TradeAction.HOLD;
    }
    return Optional.of(new TradeDecisionEvaluation(decision, results));
  }
}
