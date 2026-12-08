package com.alphaflow.engine.decisions;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Chronologically ordered fast, medium, and slow EMA value windows for alignment evaluation. */
public record EmaSeriesWindow(
    List<Map<String, BigDecimal>> fastBars,
    List<Map<String, BigDecimal>> mediumBars,
    List<Map<String, BigDecimal>> slowBars) {

  public EmaSeriesWindow {
    fastBars = List.copyOf(fastBars);
    mediumBars = List.copyOf(mediumBars);
    slowBars = List.copyOf(slowBars);
  }

  public static EmaSeriesWindow empty() {
    return new EmaSeriesWindow(List.of(), List.of(), List.of());
  }
}
