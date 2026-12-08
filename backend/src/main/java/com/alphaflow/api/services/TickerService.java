package com.alphaflow.api.services;

import com.alphaflow.api.dtos.TickerDto;
import com.alphaflow.api.mappers.TickerMapper;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.common.exceptions.ResourceNotFoundException;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.TickerRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@Slf4j
public class TickerService {

  private final TickerRepository tickerRepository;
  private final DailyTradeDecisionRepository dailyTradeDecisionRepository;

  public TickerService(
      TickerRepository tickerRepository,
      DailyTradeDecisionRepository dailyTradeDecisionRepository) {
    this.tickerRepository = tickerRepository;
    this.dailyTradeDecisionRepository = dailyTradeDecisionRepository;
  }

  public Ticker getTicker(String symbol) {
    log.debug("Fetching ticker entity for symbol: {}", symbol);

    return tickerRepository
        .findByTickerSymbolIgnoreCase(symbol)
        .orElseThrow(() -> {
          log.warn("Ticker not found for symbol: {}", symbol);

          return new ResourceNotFoundException("Ticker not found: " + symbol);
        });
  }

  public TickerDto getTickerBySymbol(String symbol) {
    log.debug("Fetching ticker for symbol: {}", symbol);

    Ticker ticker = getTicker(symbol);
    DailyTradeDecision latest =
        dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker).orElse(null);
    TradeAction action = (latest != null) ? latest.getDecision() : null;
    TradeConviction conviction = (latest != null) ? latest.getConviction() : null;
    return TickerMapper.toDto(ticker, action, conviction);
  }

  public List<TickerDto> getAllTickers() {
    Map<Long, DailyTradeDecision> latestByTickerId =
        dailyTradeDecisionRepository.findLatestDecisionsForActiveTickers().stream()
            .collect(
                Collectors.toMap(
                    decision -> decision.getTicker().getTickerId(),
                    Function.identity(),
                    (left, right) -> left));
    return tickerRepository.findByIsActiveTrue().stream()
        .map(
            ticker -> {
              DailyTradeDecision latest = latestByTickerId.get(ticker.getTickerId());
              TradeAction action = (latest != null) ? latest.getDecision() : null;
              TradeConviction conviction = (latest != null) ? latest.getConviction() : null;
              return TickerMapper.toDto(ticker, action, conviction);
            })
        .toList();
  }
}
