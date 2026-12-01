package com.alphaflow.api.dtos;

import com.alphaflow.common.enums.TradeAction;
import java.time.LocalDate;
import java.util.List;

public record LatestTradeDecisionDto(
    LocalDate date, TradeAction decision, List<TradeRuleVerdictDto> rules) {

  public LatestTradeDecisionDto {
    rules = List.copyOf(rules);
  }
}
