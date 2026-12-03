package com.alphaflow.engine.decisions;

/** Pluggable strategy interface for an individual trade decision criterion. */
public interface TradeRule {

  /**
   * Returns the stable identifier for this rule (e.g. {@code WEEKLY_MACD}).
   *
   * @return unique rule name
   */
  String getRuleName();

  /**
   * Evaluates the rule against the provided indicator context.
   *
   * @param context indicator bar context for a single evaluation date
   * @return rule evaluation result containing verdict, condition, and data-sufficiency flag
   */
  TradeRuleResult evaluate(TradeDecisionContext context);
}
