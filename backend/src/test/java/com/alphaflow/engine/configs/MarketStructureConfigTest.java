package com.alphaflow.engine.configs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MarketStructureConfigTest {

  @Test
  void testConfigConstants() {
    assertEquals(14, MarketStructureConfig.ATR_PERIOD);
    assertEquals(0, new BigDecimal("2.0").compareTo(MarketStructureConfig.SWING_ATR_MULTIPLIER));
  }
}
