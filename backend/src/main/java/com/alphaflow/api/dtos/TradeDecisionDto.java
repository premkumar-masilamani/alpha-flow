package com.alphaflow.api.dtos;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import java.time.LocalDate;
import java.util.List;

public record TradeDecisionDto(
    LocalDate date,
    TradeAction decision,
    TradeConviction conviction,
    List<TradeRuleVerdictDto> rules) {

  public TradeDecisionDto {
    rules = List.copyOf(rules);
  }
}
