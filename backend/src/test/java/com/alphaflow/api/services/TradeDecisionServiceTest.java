package com.alphaflow.api.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.api.dtos.LatestTradeDecisionDto;
import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.engine.calculators.cache.IndicatorDefinitions;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionContextBuilder;
import com.alphaflow.engine.decisions.TradeDecisionEvaluation;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.engine.decisions.WeeklyMacdTradeRule;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import com.alphaflow.persistence.repositories.DailyIndicatorRepository;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.WeeklyIndicatorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

class TradeDecisionServiceTest {

  private DailyTradeDecisionRepository dailyTradeDecisionRepository;
  private DailyIndicatorRepository dailyIndicatorRepository;
  private WeeklyIndicatorRepository weeklyIndicatorRepository;
  private IndicatorDefinitions indicatorDefinitions;
  private TradeDecisionEvaluator tradeDecisionEvaluator;
  private TradeDecisionService service;

  private Ticker ticker;
  private IndicatorDefinition macdDef;
  private IndicatorDefinition stochDef;
  private IndicatorDefinition rsiDef;

  @BeforeEach
  void setUp() {
    dailyTradeDecisionRepository = mock(DailyTradeDecisionRepository.class);
    dailyIndicatorRepository = mock(DailyIndicatorRepository.class);
    weeklyIndicatorRepository = mock(WeeklyIndicatorRepository.class);
    indicatorDefinitions = mock(IndicatorDefinitions.class);
    tradeDecisionEvaluator = mock(TradeDecisionEvaluator.class);

    service =
        new TradeDecisionService(
            dailyTradeDecisionRepository,
            dailyIndicatorRepository,
            weeklyIndicatorRepository,
            indicatorDefinitions,
            tradeDecisionEvaluator);

    ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").build();
    macdDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(10L)
            .indicatorType(IndicatorType.MACD)
            .source(PriceSource.CLOSE)
            .params(TradeDecisionContextBuilder.MACD_PARAMS)
            .build();
    stochDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(20L)
            .indicatorType(IndicatorType.STOCHASTIC)
            .source(PriceSource.CLOSE)
            .params(TradeDecisionContextBuilder.STOCHASTIC_PARAMS)
            .build();
    rsiDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(30L)
            .indicatorType(IndicatorType.RSI)
            .source(PriceSource.CLOSE)
            .params(TradeDecisionContextBuilder.RSI_PARAMS)
            .build();

    when(indicatorDefinitions.getDefinitions()).thenReturn(List.of(macdDef, stochDef, rsiDef));
  }

  @Test
  void testGetTradeDecisionsMapsPaginatedResults() {
    LocalDate date = LocalDate.of(2026, 11, 27);
    DailyTradeDecision entity =
        DailyTradeDecision.builder()
            .ticker(ticker)
            .priceDate(date)
            .decision(TradeAction.BUY)
            .build();

    when(dailyTradeDecisionRepository.findByTickerOrderByPriceDateDesc(
            ticker, PageRequest.of(0, 10)))
        .thenReturn(new PageImpl<>(List.of(entity)));

    List<TradeDecisionDto> result = service.getTradeDecisions(ticker, 0, 10);
    assertEquals(1, result.size());
    assertEquals(date, result.getFirst().date());
    assertEquals(TradeAction.BUY, result.getFirst().decision());
  }

  @Test
  void testGetLatestTradeDecisionReturnsBreakdownWhenPresent() {
    LocalDate date = LocalDate.of(2026, 11, 27);
    DailyTradeDecision entity =
        DailyTradeDecision.builder()
            .ticker(ticker)
            .priceDate(date)
            .decision(TradeAction.HOLD)
            .build();

    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(Optional.of(entity));

    DailyIndicator stochIndicator =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(stochDef)
            .priceDate(date)
            .values(Map.of("k", new BigDecimal("50"), "d", new BigDecimal("45")))
            .build();
    DailyIndicator rsiIndicator =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(rsiDef)
            .priceDate(date)
            .values(Map.of("value", new BigDecimal("55")))
            .build();
    WeeklyIndicator macdIndicator =
        WeeklyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(macdDef)
            .priceDate(LocalDate.of(2026, 11, 23))
            .values(Map.of("macd", BigDecimal.ONE, "signal", BigDecimal.ZERO))
            .build();

    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), eq(date)))
        .thenReturn(List.of(stochIndicator, rsiIndicator));
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), eq(date)))
        .thenReturn(List.of(macdIndicator));

    TradeRuleResult ruleResult =
        TradeRuleResult.signal(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            WeeklyMacdTradeRule.CONDITION_UPTICK,
            Map.of("macd", BigDecimal.ONE, "signal", BigDecimal.ZERO));
    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenReturn(
            Optional.of(new TradeDecisionEvaluation(TradeAction.HOLD, List.of(ruleResult))));

    Optional<LatestTradeDecisionDto> result = service.getLatestTradeDecision(ticker);
    assertTrue(result.isPresent());
    assertEquals(date, result.get().date());
    assertEquals(TradeAction.HOLD, result.get().decision());
    assertEquals(1, result.get().rules().size());
    assertEquals(WeeklyMacdTradeRule.RULE_NAME, result.get().rules().getFirst().ruleName());
    assertEquals(BigDecimal.ONE, result.get().rules().getFirst().values().get("macd"));
  }

  @Test
  void testGetLatestTradeDecisionReturnsEmptyWhenNonePersisted() {
    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(Optional.empty());

    assertTrue(service.getLatestTradeDecision(ticker).isEmpty());
  }
}
