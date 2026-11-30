package com.alphaflow.persistence.enums;

import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

@Getter
public enum IndicatorStateKey {
  EMA("ema"),
  FAST_EMA("fastEma"),
  SLOW_EMA("slowEma"),
  SIGNAL_EMA("signalEma"),
  AVG_GAIN("avgGain"),
  AVG_LOSS("avgLoss"),
  PRICE_CLOSE("priceClose");

  private final String value;

  IndicatorStateKey(String value) {
    this.value = value;
  }

  public static IndicatorStateKey from(String text) {
    if (StringUtils.isNotBlank(text)) {
      String normalized = text.trim();
      for (IndicatorStateKey key : values()) {
        if (key.name().equalsIgnoreCase(normalized) || key.value.equalsIgnoreCase(normalized)) {
          return key;
        }
      }
      throw new IllegalArgumentException("Unknown indicator state key: " + text);
    } else {
      return null;
    }
  }
}
