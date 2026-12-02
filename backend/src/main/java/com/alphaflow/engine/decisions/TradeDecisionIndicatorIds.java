package com.alphaflow.engine.decisions;

import java.util.List;

/**
 * Resolved database IDs and oscillator band thresholds sourced from {@code indicator_definitions}
 * for trade decision evaluation.
 */
public record TradeDecisionIndicatorIds(
    Long macdDefinitionId,
    Long stochasticDefinitionId,
    Long rsiDefinitionId,
    Long emaFastDefinitionId,
    Long emaMediumDefinitionId,
    Long emaSlowDefinitionId,
    Long volumeSmaDefinitionId,
    OscillatorBands oscillatorBands) {

  public List<Long> dailyDefinitionIds() {
    return List.of(
        stochasticDefinitionId,
        rsiDefinitionId,
        emaFastDefinitionId,
        emaMediumDefinitionId,
        emaSlowDefinitionId,
        volumeSmaDefinitionId);
  }
}
