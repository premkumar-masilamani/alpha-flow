package com.alphaflow.common.enums;

/** Role of a {@code TradeRule} inside {@code TradeDecisionEvaluator}. */
public enum TradeRuleCategory {
  /** Required rule that participates in strict consensus for {@code BUY} / {@code SELL} / {@code HOLD}. */
  SIGNAL,
  /** Advisory confirmation rule that sizes conviction ({@code HIGH} vs. {@code CAUTIOUS}) without vetoing. */
  CONFIRMATION
}
