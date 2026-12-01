package com.alphaflow.api.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphaflow.api.dtos.LatestTradeDecisionDto;
import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.api.services.TradeDecisionService;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.persistence.entities.Ticker;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class TradeDecisionControllerTest {

  private TradeDecisionService tradeDecisionService;
  private TickerService tickerService;
  private TradeDecisionController controller;
  private Ticker ticker;

  @BeforeEach
  void setUp() {
    tradeDecisionService = mock(TradeDecisionService.class);
    tickerService = mock(TickerService.class);
    controller = new TradeDecisionController(tradeDecisionService, tickerService);
    ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").build();
  }

  @Test
  void testGetTradeDecisionsClampsSizeAndDelegates() {
    List<TradeDecisionDto> expected =
        List.of(new TradeDecisionDto(LocalDate.of(2026, 11, 27), TradeAction.BUY));
    when(tickerService.getTicker("AAPL")).thenReturn(ticker);
    when(tradeDecisionService.getTradeDecisions(ticker, 0, 1000)).thenReturn(expected);

    List<TradeDecisionDto> actual = controller.getTradeDecisions("AAPL", 0, 5000);
    assertEquals(expected, actual);
    verify(tradeDecisionService).getTradeDecisions(ticker, 0, 1000);
  }

  @Test
  void testGetLatestTradeDecisionReturnsOkWhenPresent() {
    LatestTradeDecisionDto dto =
        new LatestTradeDecisionDto(LocalDate.of(2026, 11, 27), TradeAction.BUY, List.of());
    when(tickerService.getTicker("AAPL")).thenReturn(ticker);
    when(tradeDecisionService.getLatestTradeDecision(ticker)).thenReturn(Optional.of(dto));

    ResponseEntity<LatestTradeDecisionDto> response = controller.getLatestTradeDecision("AAPL");
    assertEquals(HttpStatus.OK, response.getStatusCode());
    assertEquals(dto, response.getBody());
  }

  @Test
  void testGetLatestTradeDecisionReturnsNoContentWhenEmpty() {
    when(tickerService.getTicker("AAPL")).thenReturn(ticker);
    when(tradeDecisionService.getLatestTradeDecision(ticker)).thenReturn(Optional.empty());

    ResponseEntity<LatestTradeDecisionDto> response = controller.getLatestTradeDecision("AAPL");
    assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
    assertNull(response.getBody());
  }
}
