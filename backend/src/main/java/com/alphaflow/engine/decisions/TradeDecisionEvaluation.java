package com.alphaflow.engine.decisions;

import com.alphaflow.common.enums.TradeAction;
import java.util.List;

/** Consensus trade decision along with each participating rule's individual verdict. */
public record TradeDecisionEvaluation(TradeAction decision, List<TradeRuleResult> ruleResults) {

  public TradeDecisionEvaluation {
    ruleResults = List.copyOf(ruleResults);
  }
}
