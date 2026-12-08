package com.alphaflow.api.controllers;

import com.alphaflow.api.controllers.generic.PaginationConstants;
import com.alphaflow.api.dtos.ChartPatternDto;
import com.alphaflow.api.services.ChartPatternService;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.enums.ChartPatternStatus;
import java.time.LocalDate;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Slf4j
public class ChartPatternController {

  private final ChartPatternService chartPatternService;
  private final TickerService tickerService;

  public ChartPatternController(
      ChartPatternService chartPatternService, TickerService tickerService) {
    this.chartPatternService = chartPatternService;
    this.tickerService = tickerService;
  }

  @GetMapping("/tickers/{symbol}/chart-patterns")
  public List<ChartPatternDto> getChartPatterns(
      @PathVariable String symbol,
      @RequestParam Timeframe timeframe,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam(required = false) List<ChartPatternStatus> statuses,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_PARAM) int page,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_SIZE_PARAM) int size) {

    int finalSize =
        Math.clamp(size, PaginationConstants.MIN_PAGE_SIZE, PaginationConstants.MAX_PAGE_SIZE);
    log.info(
        "Request to get chart patterns for ticker: {}, timeframe: {}, date: {}, statuses: {}, page: {}, size: {}",
        symbol,
        timeframe,
        date,
        statuses,
        page,
        finalSize);

    Ticker ticker = tickerService.getTicker(symbol);

    return chartPatternService.getPatterns(ticker, timeframe, date, statuses, page, finalSize);
  }
}
