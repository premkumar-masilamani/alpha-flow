package com.alphaflow.common.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Locale;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

@Getter
public enum TradeAction {
  BUY("BUY"),
  SELL("SELL"),
  HOLD("HOLD");

  private final String value;

  TradeAction(String value) {
    this.value = value;
  }

  @JsonValue
  public String getValue() {
    return value;
  }

  @JsonCreator
  public static TradeAction from(String text) {
    if (StringUtils.isNotBlank(text)) {
      String normalized = text.trim().toUpperCase(Locale.ROOT);
      for (TradeAction action : values()) {
        if (action.name().equals(normalized)) {
          return action;
        }
      }
      throw new IllegalArgumentException("Unknown trade action: " + text);
    } else {
      return null;
    }
  }
}
