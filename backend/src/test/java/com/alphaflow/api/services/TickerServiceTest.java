package com.alphaflow.api.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.api.dtos.TickerDto;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.common.exceptions.ResourceNotFoundException;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.TickerRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TickerServiceTest {

  @Test
  void testGetTickerSuccess() {
    Ticker ticker = new Ticker();
    ticker.setTickerId(1L);
    ticker.setTickerSymbol("AAPL");
    ticker.setTickerName("Apple Inc.");
    ticker.setTickerType(com.alphaflow.persistence.enums.TickerType.STOCK);
    ticker.setCountry(com.alphaflow.persistence.enums.Country.US);
    ticker.setActive(true);

    TickerRepository repo = mock(TickerRepository.class);
    DailyTradeDecisionRepository decisionRepo = mock(DailyTradeDecisionRepository.class);
    when(repo.findByTickerSymbolIgnoreCase("AAPL")).thenReturn(Optional.of(ticker));

    TickerService service = new TickerService(repo, decisionRepo);
    Ticker result = service.getTicker("AAPL");

    assertEquals("AAPL", result.getTickerSymbol());
    assertEquals("Apple Inc.", result.getTickerName());
    assertEquals(com.alphaflow.persistence.enums.TickerType.STOCK, result.getTickerType());
    assertEquals(com.alphaflow.persistence.enums.Country.US, result.getCountry());
  }

  @Test
  void testGetTickerNotFound() {
    TickerRepository repo = mock(TickerRepository.class);
    DailyTradeDecisionRepository decisionRepo = mock(DailyTradeDecisionRepository.class);
    when(repo.findByTickerSymbolIgnoreCase("MSFT")).thenReturn(Optional.empty());

    TickerService service = new TickerService(repo, decisionRepo);

    assertThrows(ResourceNotFoundException.class, () -> service.getTicker("MSFT"));
  }

  @Test
  void testGetTickerBySymbolSuccess() {
    Ticker ticker = new Ticker();
    ticker.setTickerId(1L);
    ticker.setTickerSymbol("AAPL");
    ticker.setTickerName("Apple Inc.");
    ticker.setTickerType(com.alphaflow.persistence.enums.TickerType.STOCK);
    ticker.setCountry(com.alphaflow.persistence.enums.Country.US);
    ticker.setActive(true);

    TickerRepository repo = mock(TickerRepository.class);
    DailyTradeDecisionRepository decisionRepo = mock(DailyTradeDecisionRepository.class);
    when(repo.findByTickerSymbolIgnoreCase("AAPL")).thenReturn(Optional.of(ticker));
    when(decisionRepo.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(
            Optional.of(
                DailyTradeDecision.builder()
                    .decision(TradeAction.SELL)
                    .conviction(TradeConviction.CAUTIOUS)
                    .build()));

    TickerService service = new TickerService(repo, decisionRepo);
    TickerDto dto = service.getTickerBySymbol("AAPL");

    assertEquals("AAPL", dto.tickerSymbol());
    assertEquals("Apple Inc.", dto.tickerName());
    assertEquals(com.alphaflow.persistence.enums.TickerType.STOCK, dto.tickerType());
    assertEquals(com.alphaflow.persistence.enums.Country.US, dto.country());
    assertEquals(TradeAction.SELL, dto.tradeDecision());
    assertEquals(TradeConviction.CAUTIOUS, dto.tradeConviction());
  }

  @Test
  void testGetTickerBySymbolNotFound() {
    TickerRepository repo = mock(TickerRepository.class);
    DailyTradeDecisionRepository decisionRepo = mock(DailyTradeDecisionRepository.class);
    when(repo.findByTickerSymbolIgnoreCase("MSFT")).thenReturn(Optional.empty());

    TickerService service = new TickerService(repo, decisionRepo);

    assertThrows(ResourceNotFoundException.class, () -> service.getTickerBySymbol("MSFT"));
  }

  @Test
  void testGetAllTickers() {
    Ticker tickerStock = new Ticker();
    tickerStock.setTickerId(1L);
    tickerStock.setTickerSymbol("AAPL");
    tickerStock.setTickerName("Apple Inc.");
    tickerStock.setTickerType(com.alphaflow.persistence.enums.TickerType.STOCK);
    tickerStock.setCountry(com.alphaflow.persistence.enums.Country.US);
    tickerStock.setActive(true);

    Ticker tickerIndex = new Ticker();
    tickerIndex.setTickerId(2L);
    tickerIndex.setTickerSymbol("^NSEI");
    tickerIndex.setTickerName("NIFTY 50");
    tickerIndex.setTickerType(com.alphaflow.persistence.enums.TickerType.INDEX);
    tickerIndex.setCountry(com.alphaflow.persistence.enums.Country.IN);
    tickerIndex.setActive(true);

    TickerRepository repo = mock(TickerRepository.class);
    DailyTradeDecisionRepository decisionRepo = mock(DailyTradeDecisionRepository.class);
    when(repo.findByIsActiveTrue()).thenReturn(List.of(tickerStock, tickerIndex));
    DailyTradeDecision aaplDecision =
        DailyTradeDecision.builder()
            .ticker(tickerStock)
            .decision(TradeAction.BUY)
            .conviction(TradeConviction.HIGH)
            .build();
    when(decisionRepo.findLatestDecisionsForActiveTickers()).thenReturn(List.of(aaplDecision));

    TickerService service = new TickerService(repo, decisionRepo);
    List<TickerDto> list = service.getAllTickers();

    assertEquals(2, list.size());
    assertEquals("AAPL", list.getFirst().tickerSymbol());
    assertEquals(com.alphaflow.persistence.enums.TickerType.STOCK, list.getFirst().tickerType());
    assertEquals(com.alphaflow.persistence.enums.Country.US, list.getFirst().country());
    assertEquals(TradeAction.BUY, list.getFirst().tradeDecision());
    assertEquals(TradeConviction.HIGH, list.getFirst().tradeConviction());
    assertEquals("^NSEI", list.getLast().tickerSymbol());
    assertEquals(com.alphaflow.persistence.enums.TickerType.INDEX, list.getLast().tickerType());
    assertEquals(com.alphaflow.persistence.enums.Country.IN, list.getLast().country());
    assertNull(list.getLast().tradeDecision());
    assertNull(list.getLast().tradeConviction());
  }
}
