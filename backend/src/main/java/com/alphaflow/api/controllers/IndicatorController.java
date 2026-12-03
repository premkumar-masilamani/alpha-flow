package com.alphaflow.api.controllers;

import com.alphaflow.api.controllers.generic.PaginationConstants;
import com.alphaflow.api.dtos.IndicatorConfigDto;
import com.alphaflow.api.dtos.IndicatorSeriesDto;
import com.alphaflow.api.services.IndicatorService;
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
public class IndicatorController {

  private final IndicatorService indicatorService;
  private final TickerService tickerService;

  public IndicatorController(IndicatorService indicatorService, TickerService tickerService) {
    this.indicatorService = indicatorService;
    this.tickerService = tickerService;
  }

  @GetMapping("/indicator-definitions")
  public List<IndicatorConfigDto> getConfiguredIndicators() {
    log.info("Request to get configured indicators");
    return indicatorService.getConfiguredIndicators();
  }

  @GetMapping("/tickers/{symbol}/indicators")
  public List<IndicatorSeriesDto> getIndicatorSeries(
      @PathVariable String symbol,
      @RequestParam Timeframe timeframe,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_PARAM) int page,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_SIZE_PARAM) int size) {

    int finalSize =
        Math.clamp(size, PaginationConstants.MIN_PAGE_SIZE, PaginationConstants.MAX_PAGE_SIZE);
    Ticker ticker = tickerService.getTicker(symbol);
    return indicatorService.getIndicatorSeries(ticker, timeframe, page, finalSize);
  }
}
