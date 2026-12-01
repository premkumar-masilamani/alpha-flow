package com.alphaflow.persistence.entities;

import com.alphaflow.common.enums.TradeAction;
import java.math.BigDecimal;
import java.util.Map;

/** JSONB-persisted breakdown of an individual trade decision rule evaluation. */
public record TradeRuleDetail(
    String ruleName, TradeAction action, String condition, Map<String, BigDecimal> values) {

  public TradeRuleDetail {
    values = Map.copyOf(values);
  }
}
