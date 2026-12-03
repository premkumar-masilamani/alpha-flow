package com.alphaflow.api.controllers;

import com.alphaflow.api.services.TickerDataResetService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Slf4j
public class TickerResetController {

  private final TickerDataResetService tickerDataResetService;

  public TickerResetController(TickerDataResetService tickerDataResetService) {
    this.tickerDataResetService = tickerDataResetService;
  }

  @DeleteMapping("/tickers/{symbol}/data")
  public ResponseEntity<Void> resetTickerData(@PathVariable String symbol) {
    log.info("Request to reset all data for ticker: {}", symbol);
    tickerDataResetService.resetTickerData(symbol);
    return ResponseEntity.ok().build();
  }
}
