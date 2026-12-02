package com.alphaflow.engine.calculators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.calculators.cache.IndicatorDefinitions;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionEvaluation;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeDecisionIndicatorIds;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.engine.decisions.WeeklyMacdTradeRule;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.enums.IndicatorParamKey;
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
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class TradeDecisionCalculatorTest {

  private DailyTradeDecisionRepository dailyTradeDecisionRepository;
  private DailyIndicatorRepository dailyIndicatorRepository;
  private WeeklyIndicatorRepository weeklyIndicatorRepository;
  private IndicatorDefinitions indicatorDefinitions;
  private TradeDecisionEvaluator tradeDecisionEvaluator;
  private TradeDecisionCalculator calculator;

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

    calculator =
        new TradeDecisionCalculator(
            dailyTradeDecisionRepository,
            dailyIndicatorRepository,
            weeklyIndicatorRepository,
            indicatorDefinitions,
            tradeDecisionEvaluator);

    ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").isActive(true).build();
    macdDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(10L)
            .indicatorType(IndicatorType.MACD)
            .source(PriceSource.CLOSE)
            .params(
                Map.of(
                    IndicatorParamKey.FAST.getValue(),
                    12,
                    IndicatorParamKey.SLOW.getValue(),
                    26,
                    IndicatorParamKey.SIGNAL.getValue(),
                    9))
            .build();
    stochDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(20L)
            .indicatorType(IndicatorType.STOCHASTIC)
            .source(PriceSource.CLOSE)
            .params(
                Map.of(
                    IndicatorParamKey.K.getValue(),
                    14,
                    IndicatorParamKey.K_SMOOTH.getValue(),
                    3,
                    IndicatorParamKey.D_SMOOTH.getValue(),
                    3,
                    IndicatorParamKey.UPPER_BAND.getValue(),
                    80,
                    IndicatorParamKey.LOWER_BAND.getValue(),
                    20))
            .build();
    rsiDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(30L)
            .indicatorType(IndicatorType.RSI)
            .source(PriceSource.CLOSE)
            .params(
                Map.of(
                    IndicatorParamKey.PERIOD.getValue(),
                    14,
                    IndicatorParamKey.UPPER_BAND.getValue(),
                    70,
                    IndicatorParamKey.LOWER_BAND.getValue(),
                    30))
            .build();

    when(indicatorDefinitions.getDefinitions()).thenReturn(List.of(macdDef, stochDef, rsiDef));
  }

  @Test
  void testJobNameAndShouldRun() {
    assertEquals(TradeDecisionCalculator.JOB_NAME, calculator.getJobName());

    when(dailyTradeDecisionRepository.hasPendingTradeDecisions()).thenReturn(true);
    assertTrue(calculator.shouldRun(null));

    when(dailyTradeDecisionRepository.hasPendingTradeDecisions()).thenReturn(false);
    assertFalse(calculator.shouldRun(null));
  }

  @Test
  @SuppressWarnings("unchecked")
  void testFullBackfillPersistsEligibleDatesAndSkipsWarmupDates() {
    LocalDate day1 = LocalDate.of(2026, 11, 25);
    LocalDate day2 = LocalDate.of(2026, 11, 26);

    when(dailyTradeDecisionRepository.findTickersWithPendingTradeDecisions())
        .thenReturn(List.of(ticker));
    when(dailyTradeDecisionRepository.findLatestPriceDateByTicker(ticker))
        .thenReturn(Optional.empty());

    DailyIndicator stoch1 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(stochDef)
            .priceDate(day1)
            .values(Map.of("k", new BigDecimal("40"), "d", new BigDecimal("45")))
            .build();
    DailyIndicator stoch2 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(stochDef)
            .priceDate(day2)
            .values(Map.of("k", new BigDecimal("50"), "d", new BigDecimal("46")))
            .build();
    DailyIndicator rsi2 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(rsiDef)
            .priceDate(day2)
            .values(Map.of("value", new BigDecimal("55")))
            .build();
    WeeklyIndicator weeklyMacd =
        WeeklyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(macdDef)
            .priceDate(LocalDate.of(2026, 11, 23))
            .values(Map.of("macd", BigDecimal.ONE, "signal", BigDecimal.ZERO))
            .build();

    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker),
            anyCollection(),
            eq(TradeDecisionCalculator.MIN_HISTORY_DATE),
            eq(TradeDecisionCalculator.MAX_HISTORY_DATE)))
        .thenReturn(List.of(stoch1, stoch2, rsi2));
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker),
            anyCollection(),
            eq(TradeDecisionCalculator.MIN_HISTORY_DATE),
            eq(TradeDecisionCalculator.MAX_HISTORY_DATE)))
        .thenReturn(List.of(weeklyMacd));

    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenAnswer(invocation -> {
          TradeDecisionContext ctx = invocation.getArgument(0);
          if (ctx.evaluationDate().equals(day2)) {
            TradeRuleResult macdResult =
                TradeRuleResult.signal(
                    WeeklyMacdTradeRule.RULE_NAME,
                    TradeAction.BUY,
                    TradeRuleCondition.MACD_UPTICK,
                    Map.of(
                        TradeRuleValueKey.MACD.getValue(),
                        BigDecimal.ONE,
                        TradeRuleValueKey.SIGNAL.getValue(),
                        BigDecimal.ZERO));
            return Optional.of(new TradeDecisionEvaluation(TradeAction.BUY, List.of(macdResult)));
          }
          return Optional.empty();
        });

    calculator.execute(null);

    ArgumentCaptor<List<DailyTradeDecision>> captor = ArgumentCaptor.forClass(List.class);
    verify(dailyTradeDecisionRepository).saveAll(captor.capture());
    assertEquals(1, captor.getValue().size());
    assertEquals(day2, captor.getValue().getFirst().getPriceDate());
    assertEquals(TradeAction.BUY, captor.getValue().getFirst().getDecision());
    assertEquals(1, captor.getValue().getFirst().getRuleDetails().size());
    assertEquals(
        WeeklyMacdTradeRule.RULE_NAME,
        captor.getValue().getFirst().getRuleDetails().getFirst().ruleName());
  }

  @Test
  void testIncrementalRunUsesLookbackBufferAndHandlesNoEligibleDecisions() {
    LocalDate lastComputed = LocalDate.of(2026, 11, 25);
    LocalDate nextDay = LocalDate.of(2026, 11, 26);

    when(dailyTradeDecisionRepository.findTickersWithPendingTradeDecisions())
        .thenReturn(List.of(ticker));
    when(dailyTradeDecisionRepository.findLatestPriceDateByTicker(ticker))
        .thenReturn(Optional.of(lastComputed));

    DailyIndicator stochNext =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(stochDef)
            .priceDate(nextDay)
            .values(Map.of("k", new BigDecimal("50"), "d", new BigDecimal("46")))
            .build();

    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker),
            anyCollection(),
            eq(lastComputed.minusDays(TradeDecisionCalculator.DAILY_LOOKBACK_BUFFER_DAYS)),
            eq(TradeDecisionCalculator.MAX_HISTORY_DATE)))
        .thenReturn(List.of(stochNext));
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker),
            anyCollection(),
            eq(lastComputed.minusWeeks(TradeDecisionCalculator.WEEKLY_LOOKBACK_BUFFER_WEEKS)),
            eq(TradeDecisionCalculator.MAX_HISTORY_DATE)))
        .thenReturn(List.of());
    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenReturn(Optional.empty());

    calculator.execute(null);

    verify(dailyTradeDecisionRepository, never()).saveAll(any());
  }

  @Test
  void testExecuteUsesSelfProxyAndIsolatesPerTickerException() {
    Ticker failingTicker =
        Ticker.builder().tickerId(2L).tickerSymbol("FAIL").isActive(true).build();
    TradeDecisionCalculator proxyMock = mock(TradeDecisionCalculator.class);
    ReflectionTestUtils.setField(calculator, "self", proxyMock);

    when(dailyTradeDecisionRepository.findTickersWithPendingTradeDecisions())
        .thenReturn(List.of(failingTicker, ticker));
    doThrow(new RuntimeException("DB error"))
        .when(proxyMock)
        .computeTradeDecisionsForTicker(eq(failingTicker), any(TradeDecisionIndicatorIds.class));

    calculator.execute(null);

    verify(proxyMock)
        .computeTradeDecisionsForTicker(eq(failingTicker), any(TradeDecisionIndicatorIds.class));
    verify(proxyMock)
        .computeTradeDecisionsForTicker(eq(ticker), any(TradeDecisionIndicatorIds.class));
  }
}
