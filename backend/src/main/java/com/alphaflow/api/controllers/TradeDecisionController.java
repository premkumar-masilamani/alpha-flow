package com.alphaflow.api.controllers;

import com.alphaflow.api.dtos.LatestTradeDecisionDto;
import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.api.services.TradeDecisionService;
import com.alphaflow.persistence.entities.Ticker;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Slf4j
public class TradeDecisionController {

  public static final int MIN_PAGE_SIZE = 1;
  public static final int MAX_PAGE_SIZE = 1000;

  private final TradeDecisionService tradeDecisionService;
  private final TickerService tickerService;

  public TradeDecisionController(
      TradeDecisionService tradeDecisionService, TickerService tickerService) {
    this.tradeDecisionService = tradeDecisionService;
    this.tickerService = tickerService;
  }

  @GetMapping("/tickers/{symbol}/trade-decisions")
  public List<TradeDecisionDto> getTradeDecisions(
      @PathVariable String symbol,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "250") int size) {
    int finalSize = Math.clamp(size, MIN_PAGE_SIZE, MAX_PAGE_SIZE);
    Ticker ticker = tickerService.getTicker(symbol);
    log.info(
        "Request to get daily trade decisions for {} (page={}, size={})",
        ticker.getTickerSymbol(),
        page,
        finalSize);
    return tradeDecisionService.getTradeDecisions(ticker, page, finalSize);
  }

  @GetMapping("/tickers/{symbol}/trade-decisions/latest")
  public ResponseEntity<LatestTradeDecisionDto> getLatestTradeDecision(
      @PathVariable String symbol) {
    Ticker ticker = tickerService.getTicker(symbol);
    log.info("Request to get latest trade decision for {}", ticker.getTickerSymbol());
    return tradeDecisionService
        .getLatestTradeDecision(ticker)
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.noContent().build());
  }
}
