package com.alphaflow.engine.configs;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class TradeDecisionConfigTest {

  @Test
  void testValidConfigurationPasses() {
    TradeDecisionConfig config = validConfig();
    assertDoesNotThrow(config::validate);
    assertEquals(new BigDecimal("80"), config.getStochasticUpperBand());
    assertEquals(new BigDecimal("20"), config.getStochasticLowerBand());
    assertEquals(new BigDecimal("70"), config.getRsiUpperBand());
    assertEquals(new BigDecimal("30"), config.getRsiLowerBand());
  }

  @Test
  void testMissingOrInvertedStochasticBandsThrow() {
    TradeDecisionConfig missingLower = validConfig();
    missingLower.setStochasticLowerBand(null);
    assertThrows(IllegalStateException.class, missingLower::validate);

    TradeDecisionConfig missingUpper = validConfig();
    missingUpper.setStochasticUpperBand(null);
    assertThrows(IllegalStateException.class, missingUpper::validate);

    TradeDecisionConfig inverted = validConfig();
    inverted.setStochasticLowerBand(new BigDecimal("80"));
    inverted.setStochasticUpperBand(new BigDecimal("80"));
    assertThrows(IllegalStateException.class, inverted::validate);
  }

  @Test
  void testMissingOrInvertedRsiBandsThrow() {
    TradeDecisionConfig missingLower = validConfig();
    missingLower.setRsiLowerBand(null);
    assertThrows(IllegalStateException.class, missingLower::validate);

    TradeDecisionConfig missingUpper = validConfig();
    missingUpper.setRsiUpperBand(null);
    assertThrows(IllegalStateException.class, missingUpper::validate);

    TradeDecisionConfig inverted = validConfig();
    inverted.setRsiLowerBand(new BigDecimal("70"));
    inverted.setRsiUpperBand(new BigDecimal("30"));
    assertThrows(IllegalStateException.class, inverted::validate);
  }

  private TradeDecisionConfig validConfig() {
    TradeDecisionConfig config = new TradeDecisionConfig();
    config.setStochasticUpperBand(new BigDecimal("80"));
    config.setStochasticLowerBand(new BigDecimal("20"));
    config.setRsiUpperBand(new BigDecimal("70"));
    config.setRsiLowerBand(new BigDecimal("30"));
    return config;
  }
}
