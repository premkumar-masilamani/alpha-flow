package com.alphaflow.engine.decisions;

/** Resolved database IDs for the three indicator definitions required by trade decision rules. */
public record TradeDecisionIndicatorIds(
    Long macdDefinitionId, Long stochasticDefinitionId, Long rsiDefinitionId) {}
