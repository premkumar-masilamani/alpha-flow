package com.alphaflow.api.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.TradeRuleDetail;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class TradeDecisionServiceTest {

  @Test
  void testGetTradeDecisionsReadsAndMapsPersistedRuleDetails() {
    DailyTradeDecisionRepository repository = mock(DailyTradeDecisionRepository.class);
    TradeDecisionService service = new TradeDecisionService(repository);

    Ticker ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").build();
    LocalDate date = LocalDate.of(2026, 11, 27);
    TradeRuleDetail macdDetail =
        new TradeRuleDetail(
            "WEEKLY_MACD",
            TradeAction.BUY,
            "UPTICK",
            Map.of("macd", BigDecimal.ONE, "signal", BigDecimal.ZERO));
    DailyTradeDecision entity =
        DailyTradeDecision.builder()
            .ticker(ticker)
            .priceDate(date)
            .decision(TradeAction.BUY)
            .conviction(TradeConviction.HIGH)
            .ruleDetails(List.of(macdDetail))
            .build();

    when(repository.findByTickerOrderByPriceDateDesc(ticker, PageRequest.of(0, 1)))
        .thenReturn(new PageImpl<>(List.of(entity)));

    List<TradeDecisionDto> result = service.getTradeDecisions(ticker, 0, 1);
    assertEquals(1, result.size());
    assertEquals(date, result.getFirst().date());
    assertEquals(TradeAction.BUY, result.getFirst().decision());
    assertEquals(TradeConviction.HIGH, result.getFirst().conviction());
    assertEquals(1, result.getFirst().rules().size());
    assertEquals("WEEKLY_MACD", result.getFirst().rules().getFirst().ruleName());
    assertEquals(BigDecimal.ONE, result.getFirst().rules().getFirst().values().get("macd"));
  }
}
