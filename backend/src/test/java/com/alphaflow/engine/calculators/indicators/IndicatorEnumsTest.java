package com.alphaflow.engine.calculators.indicators;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorStateKey;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import org.junit.jupiter.api.Test;

class IndicatorEnumsTest {

  @Test
  void testIndicatorParamKeyValuesMatchDatabaseSchema() {
    assertEquals("period", IndicatorParamKey.PERIOD.getValue());
    assertEquals("fast", IndicatorParamKey.FAST.getValue());
    assertEquals("slow", IndicatorParamKey.SLOW.getValue());
    assertEquals("signal", IndicatorParamKey.SIGNAL.getValue());
    assertEquals("k", IndicatorParamKey.K.getValue());
    assertEquals("kSmooth", IndicatorParamKey.K_SMOOTH.getValue());
    assertEquals("dSmooth", IndicatorParamKey.D_SMOOTH.getValue());
    assertEquals("stdDev", IndicatorParamKey.STD_DEV.getValue());
  }

  @Test
  void testIndicatorValueKeyValuesMatchDatabaseSchema() {
    assertEquals("value", IndicatorValueKey.VALUE.getValue());
    assertEquals("macd", IndicatorValueKey.MACD.getValue());
    assertEquals("signal", IndicatorValueKey.SIGNAL.getValue());
    assertEquals("histogram", IndicatorValueKey.HISTOGRAM.getValue());
    assertEquals("k", IndicatorValueKey.K.getValue());
    assertEquals("d", IndicatorValueKey.D.getValue());
    assertEquals("upper", IndicatorValueKey.UPPER.getValue());
    assertEquals("middle", IndicatorValueKey.MIDDLE.getValue());
    assertEquals("lower", IndicatorValueKey.LOWER.getValue());
    assertEquals("bandwidth", IndicatorValueKey.BANDWIDTH.getValue());
  }

  @Test
  void testIndicatorParamKeyFrom() {
    assertEquals(IndicatorParamKey.PERIOD, IndicatorParamKey.from("period"));
    assertEquals(IndicatorParamKey.PERIOD, IndicatorParamKey.from("PERIOD"));
    org.junit.jupiter.api.Assertions.assertNull(IndicatorParamKey.from(null));
    org.junit.jupiter.api.Assertions.assertNull(IndicatorParamKey.from(""));
    org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> IndicatorParamKey.from("unknown"));
  }

  @Test
  void testIndicatorValueKeyFrom() {
    assertEquals(IndicatorValueKey.VALUE, IndicatorValueKey.from("value"));
    assertEquals(IndicatorValueKey.VALUE, IndicatorValueKey.from("VALUE"));
    org.junit.jupiter.api.Assertions.assertNull(IndicatorValueKey.from(null));
    org.junit.jupiter.api.Assertions.assertNull(IndicatorValueKey.from(""));
    org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> IndicatorValueKey.from("unknown"));
  }

  @Test
  void testIndicatorStateKeyValuesAndFrom() {
    assertEquals("ema", IndicatorStateKey.EMA.getValue());
    assertEquals("fastEma", IndicatorStateKey.FAST_EMA.getValue());
    assertEquals("slowEma", IndicatorStateKey.SLOW_EMA.getValue());
    assertEquals("signalEma", IndicatorStateKey.SIGNAL_EMA.getValue());
    assertEquals("avgGain", IndicatorStateKey.AVG_GAIN.getValue());
    assertEquals("avgLoss", IndicatorStateKey.AVG_LOSS.getValue());
    assertEquals("priceClose", IndicatorStateKey.PRICE_CLOSE.getValue());

    assertEquals(IndicatorStateKey.FAST_EMA, IndicatorStateKey.from("fastEma"));
    assertEquals(IndicatorStateKey.FAST_EMA, IndicatorStateKey.from("FAST_EMA"));
    org.junit.jupiter.api.Assertions.assertNull(IndicatorStateKey.from(null));
    org.junit.jupiter.api.Assertions.assertNull(IndicatorStateKey.from(" "));
    org.junit.jupiter.api.Assertions.assertThrows(
        IllegalArgumentException.class, () -> IndicatorStateKey.from("unknown"));
  }
}
