package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import java.util.List;

/** Consensus trade decision, conviction tier, and each participating rule's individual verdict. */
public record TradeDecisionEvaluation(
    TradeAction decision, TradeConviction conviction, List<TradeRuleResult> ruleResults) {

  public TradeDecisionEvaluation {
    ruleResults = List.copyOf(ruleResults);
  }
}
