package com.alphaflow.api.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.services.TickerService;
import com.alphaflow.api.services.TradeDecisionService;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.persistence.entities.Ticker;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TradeDecisionControllerTest {

  @Test
  void testGetTradeDecisionsClampsSizeAndDelegates() {
    TradeDecisionService tradeDecisionService = mock(TradeDecisionService.class);
    TickerService tickerService = mock(TickerService.class);
    TradeDecisionController controller =
        new TradeDecisionController(tradeDecisionService, tickerService);
    Ticker ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").build();

    List<TradeDecisionDto> expected =
        List.of(
            new TradeDecisionDto(
                LocalDate.of(2026, 11, 27), TradeAction.BUY, TradeConviction.HIGH, List.of()));
    when(tickerService.getTicker("AAPL")).thenReturn(ticker);
    when(tradeDecisionService.getTradeDecisions(ticker, 0, 1000)).thenReturn(expected);

    List<TradeDecisionDto> actual = controller.getTradeDecisions("AAPL", 0, 5000);
    assertEquals(expected, actual);
    verify(tradeDecisionService).getTradeDecisions(ticker, 0, 1000);
  }
}
