package com.alphaflow.api.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.api.services.TradeDecisionService;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.persistence.entities.Ticker;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
        List.of(new TradeDecisionDto(LocalDate.of(2026, 11, 27), TradeAction.BUY, List.of()));
    when(tickerService.getTicker("AAPL")).thenReturn(ticker);
    when(tradeDecisionService.getTradeDecisions(ticker, 0, 1000, false)).thenReturn(expected);

    List<TradeDecisionDto> actual = controller.getTradeDecisions("AAPL", 0, 5000, false);
    assertEquals(expected, actual);
    verify(tradeDecisionService).getTradeDecisions(ticker, 0, 1000, false);
  }

  @Test
  void testGetTradeDecisionsForwardsIncludeRulesFlag() {
    List<TradeDecisionDto> expected =
        List.of(new TradeDecisionDto(LocalDate.of(2026, 11, 27), TradeAction.BUY, List.of()));
    when(tickerService.getTicker("AAPL")).thenReturn(ticker);
    when(tradeDecisionService.getTradeDecisions(ticker, 0, 1, true)).thenReturn(expected);

    List<TradeDecisionDto> actual = controller.getTradeDecisions("AAPL", 0, 1, true);
    assertEquals(expected, actual);
    verify(tradeDecisionService).getTradeDecisions(ticker, 0, 1, true);
  }
}
