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
  EMA_MEDIUM("emaMedium"),
  EMA_SLOW("emaSlow"),
  VOLUME("volume"),
  VOLUME_SMA("volumeSma"),
  OPEN("open"),
  HIGH("high"),
  LOW("low"),
  CLOSE("close");

  private final String value;

  TradeRuleValueKey(String value) {
    this.value = value;
  }
}
