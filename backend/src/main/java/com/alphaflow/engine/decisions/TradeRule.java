package com.alphaflow.engine.decisions;

/** Pluggable strategy interface for an individual trade decision criterion. */
@FunctionalInterface
public interface TradeRule {

  /**
   * Evaluates the rule against the provided indicator context.
   *
   * @param context indicator bar context for a single evaluation date
   * @return rule evaluation result containing verdict, condition, and data-sufficiency flag
   */
  TradeRuleResult evaluate(TradeDecisionContext context);
}
