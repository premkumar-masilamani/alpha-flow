package com.alphaflow.common.enums;

import lombok.Getter;

@Getter
public enum TradeRuleValueKey {
  MACD("macd"),
  SIGNAL("signal"),
  PREV_MACD("prevMacd"),
  PREV_SIGNAL("prevSignal"),
  K("k"),
  D("d"),
  PREV_K("prevK"),
  PREV_D("prevD"),
  RSI("rsi"),
  PREV_RSI("prevRsi"),
  EMA_FAST("emaFast"),
  PREV_EMA_FAST("prevEmaFast"),
  EMA_MEDIUM("emaMedium"),
  PREV_EMA_MEDIUM("prevEmaMedium"),
  EMA_SLOW("emaSlow"),
  PREV_EMA_SLOW("prevEmaSlow"),
  VOLUME("volume"),
  PREV_VOLUME("prevVolume"),
  VOLUME_SMA("volumeSma"),
  PREV_VOLUME_SMA("prevVolumeSma");

  private final String value;

  TradeRuleValueKey(String value) {
    this.value = value;
  }
}
