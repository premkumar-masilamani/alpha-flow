package com.alphaflow.engine.decisions.traderules;

import com.alphaflow.common.enums.TradeRuleCategory;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;

/** Pluggable strategy interface for an individual trade decision criterion. */
@FunctionalInterface
public interface TradeRule {

  /**
   * Returns the role of this rule in consensus evaluation. Defaults to {@link
   * TradeRuleCategory#SIGNAL}.
   */
  default TradeRuleCategory getCategory() {
    return TradeRuleCategory.SIGNAL;
  }

  /**
   * Evaluates the rule against the provided indicator context.
   *
   * @param context indicator bar context for a single evaluation date
   * @return rule evaluation result containing verdict, condition, and data-sufficiency flag
   */
  TradeRuleResult evaluate(TradeDecisionContext context);
}
