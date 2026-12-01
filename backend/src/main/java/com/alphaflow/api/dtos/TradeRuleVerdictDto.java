package com.alphaflow.api.dtos;

import com.alphaflow.common.enums.TradeAction;
import java.math.BigDecimal;
import java.util.Map;

public record TradeRuleVerdictDto(
    String ruleName, TradeAction action, String condition, Map<String, BigDecimal> values) {

  public TradeRuleVerdictDto {
    values = Map.copyOf(values);
  }
}
