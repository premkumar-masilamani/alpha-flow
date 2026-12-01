package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;

/** Result of evaluating a single {@link TradeRule}. */
public record TradeRuleResult(
    String ruleName, TradeAction action, String condition, boolean sufficientData) {

  public static final String INSUFFICIENT_DATA = "INSUFFICIENT_DATA";

  public static TradeRuleResult signal(String ruleName, TradeAction action, String condition) {
    return new TradeRuleResult(ruleName, action, condition, true);
  }

  public static TradeRuleResult insufficient(String ruleName) {
    return new TradeRuleResult(ruleName, TradeAction.HOLD, INSUFFICIENT_DATA, false);
  }
}
