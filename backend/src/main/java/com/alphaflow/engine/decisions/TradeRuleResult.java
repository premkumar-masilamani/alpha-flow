package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import java.math.BigDecimal;
import java.util.Map;

/** Result of evaluating a single {@link TradeRule}. */
public record TradeRuleResult(
    String ruleName,
    TradeAction action,
    String condition,
    Map<String, BigDecimal> values,
    boolean sufficientData) {

  public TradeRuleResult {
    values = Map.copyOf(values);
  }

  public static TradeRuleResult signal(
      String ruleName,
      TradeAction action,
      TradeRuleCondition condition,
      Map<String, BigDecimal> values) {
    return new TradeRuleResult(ruleName, action, condition.name(), values, true);
  }

  public static TradeRuleResult hold(String ruleName, Map<String, BigDecimal> values) {
    return new TradeRuleResult(ruleName, TradeAction.HOLD, null, values, true);
  }

  public static TradeRuleResult notApplicable(String ruleName, Map<String, BigDecimal> values) {
    return new TradeRuleResult(ruleName, null, null, values, true);
  }

  public static TradeRuleResult insufficient(String ruleName) {
    return new TradeRuleResult(ruleName, TradeAction.HOLD, null, Map.of(), false);
  }
}
