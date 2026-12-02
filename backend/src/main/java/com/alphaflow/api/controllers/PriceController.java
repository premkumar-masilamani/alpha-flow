package com.alphaflow.api.controllers;

import com.alphaflow.api.controllers.generic.PaginationConstants;
import com.alphaflow.api.dtos.OhlcvDto;
import com.alphaflow.api.services.DailyPriceService;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.api.services.WeeklyPriceService;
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
public class PriceController {

  private final DailyPriceService dailyPriceService;
  private final WeeklyPriceService weeklyPriceService;
  private final TickerService tickerService;

  public PriceController(
      DailyPriceService dailyPriceService,
      WeeklyPriceService weeklyPriceService,
      TickerService tickerService) {
    this.dailyPriceService = dailyPriceService;
    this.weeklyPriceService = weeklyPriceService;
    this.tickerService = tickerService;
  }

  @GetMapping("/tickers/{symbol}/prices")
  public List<OhlcvDto> getPricesForTicker(
      @PathVariable String symbol,
      @RequestParam Timeframe timeframe,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_PARAM) int page,
      @RequestParam(defaultValue = PaginationConstants.DEFAULT_PAGE_SIZE_PARAM) int size) {

    int finalSize =
        Math.clamp(size, PaginationConstants.MIN_PAGE_SIZE, PaginationConstants.MAX_PAGE_SIZE);
    log.info(
        "Request to get {} prices for ticker: {}, page: {}, size: {}",
        timeframe,
        symbol,
        page,
        finalSize);

    Ticker ticker = tickerService.getTicker(symbol);

    if (timeframe == Timeframe.DAILY) {
      return dailyPriceService.getDailyPrice(ticker, page, finalSize);
    } else if (timeframe == Timeframe.WEEKLY) {
      return weeklyPriceService.getWeeklyPrice(ticker, page, finalSize);
    } else {
      log.error("Unsupported timeframe for price data: {}", timeframe);
      throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }
  }
}
