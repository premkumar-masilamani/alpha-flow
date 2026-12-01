package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import java.math.BigDecimal;
import java.util.Map;

/** Result of evaluating a single {@link TradeRule}. */
public record TradeRuleResult(
    String ruleName,
    TradeAction action,
    String condition,
    Map<String, BigDecimal> values,
    boolean sufficientData) {

  public static final String INSUFFICIENT_DATA = "INSUFFICIENT_DATA";

  public TradeRuleResult {
    values = Map.copyOf(values);
  }

  public static TradeRuleResult signal(
      String ruleName, TradeAction action, String condition, Map<String, BigDecimal> values) {
    return new TradeRuleResult(ruleName, action, condition, values, true);
  }

  public static TradeRuleResult insufficient(String ruleName) {
    return new TradeRuleResult(ruleName, TradeAction.HOLD, INSUFFICIENT_DATA, Map.of(), false);
  }
}
