package com.alphaflow.api.controllers;

import com.alphaflow.api.controllers.generic.PaginationConstants;
import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.api.services.TradeDecisionService;
import com.alphaflow.persistence.entities.Ticker;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Slf4j
public class TradeDecisionController {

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
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_PARAM) int page,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_SIZE_PARAM) int size) {
    int finalSize =
        Math.clamp(size, PaginationConstants.MIN_PAGE_SIZE, PaginationConstants.MAX_PAGE_SIZE);
    Ticker ticker = tickerService.getTicker(symbol);
    log.info(
        "Request to get daily trade decisions for {} (page={}, size={})",
        ticker.getTickerSymbol(),
        page,
        finalSize);
    return tradeDecisionService.getTradeDecisions(ticker, page, finalSize);
  }
}
