package com.alphaflow.api.mappers;

import com.alphaflow.api.dtos.TickerDto;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.persistence.entities.Ticker;

public class TickerMapper {

  public static TickerDto toDto(
      Ticker tickerEntity, TradeAction tradeDecision, TradeConviction tradeConviction) {
    return TickerDto.builder()
        .tickerId(tickerEntity.getTickerId())
        .tickerSymbol(tickerEntity.getTickerSymbol())
        .tickerName(tickerEntity.getTickerName())
        .tickerType(tickerEntity.getTickerType())
        .country(tickerEntity.getCountry())
        .isStale(tickerEntity.isStale())
        .tradeDecision(tradeDecision)
        .tradeConviction(tradeConviction)
        .build();
  }
}
