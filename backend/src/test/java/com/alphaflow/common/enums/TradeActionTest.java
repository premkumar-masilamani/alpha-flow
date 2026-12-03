package com.alphaflow.common.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TradeActionTest {

  @Test
  void testFromParsesCaseInsensitively() {
    assertEquals(TradeAction.BUY, TradeAction.from("buy"));
    assertEquals(TradeAction.SELL, TradeAction.from(" SELL "));
    assertEquals(TradeAction.HOLD, TradeAction.from("Hold"));
    assertEquals("BUY", TradeAction.BUY.getValue());
  }

  @Test
  void testFromReturnsNullForBlankOrNull() {
    assertNull(TradeAction.from(null));
    assertNull(TradeAction.from("   "));
  }

  @Test
  void testFromThrowsForUnknownValue() {
    assertThrows(IllegalArgumentException.class, () -> TradeAction.from("SHORT"));
  }
}
