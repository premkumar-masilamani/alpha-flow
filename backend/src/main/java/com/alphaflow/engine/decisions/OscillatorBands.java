package com.alphaflow.engine.decisions;

import java.math.BigDecimal;

/** Configured oscillator upper/lower band thresholds sourced from {@code indicator_definitions}. */
public record OscillatorBands(
    BigDecimal stochasticUpperBand,
    BigDecimal stochasticLowerBand,
    BigDecimal rsiUpperBand,
    BigDecimal rsiLowerBand) {}
