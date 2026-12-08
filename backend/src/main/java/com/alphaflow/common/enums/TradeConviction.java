package com.alphaflow.common.enums;

/** Conviction tier for an actionable trade decision ({@code BUY} or {@code SELL}). */
public enum TradeConviction {
  /** All confirmation rules agree with the signal (standard 2% risk). */
  HIGH,
  /** At least one confirmation rule did not confirm the signal (reduced 1% risk). */
  CAUTIOUS
}
