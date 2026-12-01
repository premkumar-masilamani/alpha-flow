package com.alphaflow.engine.decisions;

import java.math.BigDecimal;

/**
 * Resolved database IDs and oscillator band thresholds sourced from {@code indicator_definitions}
 * for trade decision evaluation.
 */
public record TradeDecisionIndicatorIds(
    Long macdDefinitionId,
    Long stochasticDefinitionId,
    Long rsiDefinitionId,
    BigDecimal stochasticUpperBand,
    BigDecimal stochasticLowerBand,
    BigDecimal rsiUpperBand,
    BigDecimal rsiLowerBand) {}
