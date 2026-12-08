package com.alphaflow.engine.configs;

import java.math.BigDecimal;

/**
 * Central configuration constants governing shared Dow-ATR market structure swing detection and
 * trend persistence across daily and weekly timeframes.
 */
public final class MarketStructureConfig {

  /** Wilder smoothing period used to compute the rolling Average True Range (ATR) series. */
  public static final int ATR_PERIOD = 14;

  /**
   * Rolling ATR multiplier applied to Close-based retracements to confirm a Dow Theory wave
   * reversal.
   */
  public static final BigDecimal SWING_ATR_MULTIPLIER = new BigDecimal("2.0");
}
