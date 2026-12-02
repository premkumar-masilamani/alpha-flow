package com.alphaflow.api.controllers;

import com.alphaflow.api.controllers.generic.PaginationConstants;
import com.alphaflow.api.dtos.CandlestickPatternDto;
import com.alphaflow.api.services.CandlestickPatternService;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.common.enums.Timeframe;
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
public class CandlestickPatternController {

  private final CandlestickPatternService candlestickPatternService;
  private final TickerService tickerService;

  public CandlestickPatternController(
      CandlestickPatternService candlestickPatternService, TickerService tickerService) {
    this.candlestickPatternService = candlestickPatternService;
    this.tickerService = tickerService;
  }

  @GetMapping("/tickers/{symbol}/candlestick-patterns")
  public List<CandlestickPatternDto> getCandlestickPatterns(
      @PathVariable String symbol,
      @RequestParam Timeframe timeframe,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_PARAM) int page,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_SIZE_PARAM) int size) {

    int finalSize =
        Math.clamp(size, PaginationConstants.MIN_PAGE_SIZE, PaginationConstants.MAX_PAGE_SIZE);
    log.info(
        "Request to get candlestick patterns for ticker: {}, timeframe: {}, page: {}, size: {}",
        symbol,
        timeframe,
        page,
        finalSize);

    Ticker ticker = tickerService.getTicker(symbol);

    return candlestickPatternService.getPatterns(ticker, timeframe, page, finalSize);
  }
}
