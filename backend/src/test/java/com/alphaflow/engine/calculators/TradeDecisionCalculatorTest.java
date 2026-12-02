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
import com.alphaflow.engine.decisions.OscillatorBands;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionEvaluation;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeDecisionIndicatorIds;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.engine.decisions.WeeklyMacdTradeRule;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.DailyPrice;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.TradeRuleDetail;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import com.alphaflow.persistence.repositories.DailyIndicatorRepository;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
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
  private DailyPriceRepository dailyPriceRepository;
  private IndicatorDefinitions indicatorDefinitions;
  private TradeDecisionEvaluator tradeDecisionEvaluator;
  private TradeDecisionCalculator calculator;

  private Ticker ticker;
  private IndicatorDefinition macdDef;
  private IndicatorDefinition stochDef;
  private IndicatorDefinition rsiDef;
  private IndicatorDefinition emaFastDef;
  private IndicatorDefinition emaMediumDef;
  private IndicatorDefinition emaSlowDef;
  private IndicatorDefinition volumeSmaDef;
  private TradeDecisionIndicatorIds indicatorIds;

  @BeforeEach
  void setUp() {
    dailyTradeDecisionRepository = mock(DailyTradeDecisionRepository.class);
    dailyIndicatorRepository = mock(DailyIndicatorRepository.class);
    weeklyIndicatorRepository = mock(WeeklyIndicatorRepository.class);
    dailyPriceRepository = mock(DailyPriceRepository.class);
    indicatorDefinitions = mock(IndicatorDefinitions.class);
    tradeDecisionEvaluator = mock(TradeDecisionEvaluator.class);

    calculator =
        new TradeDecisionCalculator(
            dailyTradeDecisionRepository,
            dailyIndicatorRepository,
            weeklyIndicatorRepository,
            dailyPriceRepository,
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
    emaFastDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(41L)
            .indicatorType(IndicatorType.EMA)
            .source(PriceSource.CLOSE)
            .params(Map.of(IndicatorParamKey.PERIOD.getValue(), 5))
            .build();
    emaMediumDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(42L)
            .indicatorType(IndicatorType.EMA)
            .source(PriceSource.CLOSE)
            .params(Map.of(IndicatorParamKey.PERIOD.getValue(), 13))
            .build();
    emaSlowDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(43L)
            .indicatorType(IndicatorType.EMA)
            .source(PriceSource.CLOSE)
            .params(Map.of(IndicatorParamKey.PERIOD.getValue(), 26))
            .build();
    volumeSmaDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(50L)
            .indicatorType(IndicatorType.SMA)
            .source(PriceSource.VOLUME)
            .params(Map.of(IndicatorParamKey.PERIOD.getValue(), 20))
            .build();

    OscillatorBands bands =
        new OscillatorBands(
            new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));
    indicatorIds = new TradeDecisionIndicatorIds(10L, 20L, 30L, 41L, 42L, 43L, 50L, bands);

    when(indicatorDefinitions.getDefinitions())
        .thenReturn(
            List.of(macdDef, stochDef, rsiDef, emaFastDef, emaMediumDef, emaSlowDef, volumeSmaDef));
    when(dailyPriceRepository.findByTickerAndPriceDateGreaterThanEqualOrderByPriceDateAsc(
            eq(ticker), any(LocalDate.class)))
        .thenReturn(List.of());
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
    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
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
    DailyIndicator emaFast2 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(emaFastDef)
            .priceDate(day2)
            .values(Map.of("value", new BigDecimal("110")))
            .build();
    DailyIndicator emaMed2 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(emaMediumDef)
            .priceDate(day2)
            .values(Map.of("value", new BigDecimal("105")))
            .build();
    DailyIndicator emaSlow2 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(emaSlowDef)
            .priceDate(day2)
            .values(Map.of("value", new BigDecimal("100")))
            .build();
    DailyIndicator volSma2 =
        DailyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(volumeSmaDef)
            .priceDate(day2)
            .values(Map.of("value", new BigDecimal("1500000")))
            .build();
    WeeklyIndicator weeklyMacd =
        WeeklyIndicator.builder()
            .ticker(ticker)
            .indicatorDefinition(macdDef)
            .priceDate(LocalDate.of(2026, 11, 23))
            .values(Map.of("macd", BigDecimal.ONE, "signal", BigDecimal.ZERO))
            .build();
    DailyPrice price2 =
        DailyPrice.builder()
            .ticker(ticker)
            .priceDate(day2)
            .priceOpen(new BigDecimal("100"))
            .priceHigh(new BigDecimal("106"))
            .priceLow(new BigDecimal("99"))
            .priceClose(new BigDecimal("105"))
            .volume(new BigDecimal("2500000"))
            .build();

    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker),
            anyCollection(),
            eq(TradeDecisionCalculator.MIN_HISTORY_DATE),
            eq(TradeDecisionCalculator.MAX_HISTORY_DATE)))
        .thenReturn(List.of(stoch1, stoch2, rsi2, emaFast2, emaMed2, emaSlow2, volSma2));
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker),
            anyCollection(),
            eq(TradeDecisionCalculator.MIN_HISTORY_DATE),
            eq(TradeDecisionCalculator.MAX_HISTORY_DATE)))
        .thenReturn(List.of(weeklyMacd));
    when(dailyPriceRepository.findByTickerAndPriceDateGreaterThanEqualOrderByPriceDateAsc(
            eq(ticker), eq(TradeDecisionCalculator.MIN_HISTORY_DATE)))
        .thenReturn(List.of(price2));

    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenAnswer(
            invocation -> {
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
                return Optional.of(
                    new TradeDecisionEvaluation(TradeAction.BUY, List.of(macdResult)));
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
  void testIncrementalRunOutsideCurrentWeekSkipsRefreshAndHandlesNoNewDecisions() {
    LocalDate lastComputed = LocalDate.of(2026, 11, 20);
    LocalDate nextDay = LocalDate.of(2026, 11, 23);
    DailyTradeDecision existing =
        DailyTradeDecision.builder()
            .ticker(ticker)
            .priceDate(lastComputed)
            .decision(TradeAction.HOLD)
            .ruleDetails(List.of())
            .build();

    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(Optional.of(existing));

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

    calculator.computeTradeDecisionsForTicker(ticker, indicatorIds, LocalDate.of(2026, 12, 2));

    verify(dailyTradeDecisionRepository, never()).saveAll(any());
  }

  @Test
  @SuppressWarnings("unchecked")
  void testInProgressWeekRefreshesLatestDecisionWhenValuesChange() {
    LocalDate monday = LocalDate.of(2026, 11, 30);

    TradeRuleDetail oldDetail =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.SELL,
            TradeRuleCondition.MACD_DOWNTICK.name(),
            Map.of(TradeRuleValueKey.MACD.getValue(), new BigDecimal("0.51")));
    DailyTradeDecision existing =
        DailyTradeDecision.builder()
            .dailyTradeDecisionId(99L)
            .ticker(ticker)
            .priceDate(monday)
            .decision(TradeAction.HOLD)
            .ruleDetails(List.of(oldDetail))
            .build();

    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(Optional.of(existing));
    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), any(LocalDate.class)))
        .thenReturn(List.of());
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), any(LocalDate.class)))
        .thenReturn(List.of());

    TradeRuleResult updatedResult =
        TradeRuleResult.signal(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK,
            Map.of(TradeRuleValueKey.MACD.getValue(), new BigDecimal("1.66")));
    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenReturn(Optional.of(new TradeDecisionEvaluation(TradeAction.BUY, List.of(updatedResult))));

    LocalDate wednesday = LocalDate.of(2026, 12, 2);
    calculator.computeTradeDecisionsForTicker(ticker, indicatorIds, wednesday);

    ArgumentCaptor<List<DailyTradeDecision>> captor = ArgumentCaptor.forClass(List.class);
    verify(dailyTradeDecisionRepository).saveAll(captor.capture());
    assertEquals(1, captor.getValue().size());
    assertEquals(TradeAction.BUY, existing.getDecision());
    assertEquals(
        new BigDecimal("1.66"),
        existing.getRuleDetails().getFirst().values().get(TradeRuleValueKey.MACD.getValue()));
  }

  @Test
  void testInProgressWeekSkipsSaveWhenNumericallyIdenticalOrInsufficient() {
    LocalDate monday = LocalDate.of(2026, 11, 30);

    TradeRuleDetail existingDetail =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK.name(),
            Map.of(TradeRuleValueKey.MACD.getValue(), new BigDecimal("1.6600")));
    DailyTradeDecision existing =
        DailyTradeDecision.builder()
            .ticker(ticker)
            .priceDate(monday)
            .decision(TradeAction.BUY)
            .ruleDetails(List.of(existingDetail))
            .build();

    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(Optional.of(existing));
    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), any(LocalDate.class)))
        .thenReturn(List.of());
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), any(LocalDate.class)))
        .thenReturn(List.of());

    // Numerically equal (1.66 == 1.6600) -> no save
    TradeRuleResult sameResult =
        TradeRuleResult.signal(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK,
            Map.of(TradeRuleValueKey.MACD.getValue(), new BigDecimal("1.66")));
    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenReturn(Optional.of(new TradeDecisionEvaluation(TradeAction.BUY, List.of(sameResult))));

    LocalDate wednesday = LocalDate.of(2026, 12, 2);
    calculator.computeTradeDecisionsForTicker(ticker, indicatorIds, wednesday);
    verify(dailyTradeDecisionRepository, never()).saveAll(any());

    // Evaluator returns empty -> no save
    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenReturn(Optional.empty());
    calculator.computeTradeDecisionsForTicker(ticker, indicatorIds, wednesday);
    verify(dailyTradeDecisionRepository, never()).saveAll(any());
  }

  @Test
  void testInProgressWeekDetectsAllRuleDetailDiffBranches() {
    LocalDate monday = LocalDate.of(2026, 11, 30);
    LocalDate wednesday = LocalDate.of(2026, 12, 2);

    when(dailyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), any(LocalDate.class)))
        .thenReturn(List.of());
    when(weeklyIndicatorRepository.findSeriesBetween(
            eq(ticker), anyCollection(), any(LocalDate.class), any(LocalDate.class)))
        .thenReturn(List.of());

    TradeRuleDetail baseDetail =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK.name(),
            Map.of(TradeRuleValueKey.MACD.getValue(), BigDecimal.ONE));

    // 1. Different rule list size
    assertRefreshTriggersSave(
        monday, wednesday, List.of(), List.of(toResult(baseDetail)), TradeAction.BUY);
    // 2. Different rule name
    TradeRuleDetail otherName =
        new TradeRuleDetail("OTHER", TradeAction.BUY, TradeRuleCondition.MACD_UPTICK.name(), Map.of());
    assertRefreshTriggersSave(
        monday, wednesday, List.of(otherName), List.of(toResult(baseDetail)), TradeAction.BUY);
    // 3. Different rule action
    TradeRuleDetail otherAction =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.SELL,
            TradeRuleCondition.MACD_UPTICK.name(),
            Map.of(TradeRuleValueKey.MACD.getValue(), BigDecimal.ONE));
    assertRefreshTriggersSave(
        monday, wednesday, List.of(otherAction), List.of(toResult(baseDetail)), TradeAction.BUY);
    // 4. Different condition
    TradeRuleDetail otherCondition =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_POSITIVE_CROSSOVER.name(),
            Map.of(TradeRuleValueKey.MACD.getValue(), BigDecimal.ONE));
    assertRefreshTriggersSave(
        monday, wednesday, List.of(otherCondition), List.of(toResult(baseDetail)), TradeAction.BUY);
    // 5. Different value map size
    TradeRuleDetail emptyValues =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK.name(),
            Map.of());
    assertRefreshTriggersSave(
        monday, wednesday, List.of(emptyValues), List.of(toResult(baseDetail)), TradeAction.BUY);
    // 6. Missing key in existing map (same size)
    TradeRuleDetail differentKey =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK.name(),
            Map.of(TradeRuleValueKey.SIGNAL.getValue(), BigDecimal.ONE));
    assertRefreshTriggersSave(
        monday, wednesday, List.of(differentKey), List.of(toResult(baseDetail)), TradeAction.BUY);
    // 7. Same key, different value
    TradeRuleDetail differentValue =
        new TradeRuleDetail(
            WeeklyMacdTradeRule.RULE_NAME,
            TradeAction.BUY,
            TradeRuleCondition.MACD_UPTICK.name(),
            Map.of(TradeRuleValueKey.MACD.getValue(), BigDecimal.TEN));
    assertRefreshTriggersSave(
        monday, wednesday, List.of(differentValue), List.of(toResult(baseDetail)), TradeAction.BUY);
  }

  private void assertRefreshTriggersSave(
      LocalDate monday,
      LocalDate today,
      List<TradeRuleDetail> existingDetails,
      List<TradeRuleResult> updatedResults,
      TradeAction decision) {
    DailyTradeDecision existing =
        DailyTradeDecision.builder()
            .ticker(ticker)
            .priceDate(monday)
            .decision(decision)
            .ruleDetails(existingDetails)
            .build();
    when(dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker))
        .thenReturn(Optional.of(existing));
    when(tradeDecisionEvaluator.evaluate(any(TradeDecisionContext.class)))
        .thenReturn(Optional.of(new TradeDecisionEvaluation(decision, updatedResults)));

    calculator.computeTradeDecisionsForTicker(ticker, indicatorIds, today);
    assertEquals(updatedResults.size(), existing.getRuleDetails().size());
  }

  private TradeRuleResult toResult(TradeRuleDetail detail) {
    return TradeRuleResult.signal(
        detail.ruleName(),
        detail.action(),
        TradeRuleCondition.valueOf(detail.condition()),
        detail.values());
  }

  @Test
  void testExecuteUsesSelfProxyAndIsolatesPerTickerException() {
    Ticker failingTicker = Ticker.builder().tickerId(2L).tickerSymbol("FAIL").isActive(true).build();
    TradeDecisionCalculator proxyMock = mock(TradeDecisionCalculator.class);
    ReflectionTestUtils.setField(calculator, "self", proxyMock);

    when(dailyTradeDecisionRepository.findTickersWithPendingTradeDecisions())
        .thenReturn(List.of(failingTicker, ticker));
    doThrow(new RuntimeException("DB error"))
        .when(proxyMock)
        .computeTradeDecisionsForTicker(
            eq(failingTicker), any(TradeDecisionIndicatorIds.class), any(LocalDate.class));

    calculator.execute(null);

    verify(proxyMock)
        .computeTradeDecisionsForTicker(
            eq(failingTicker), any(TradeDecisionIndicatorIds.class), any(LocalDate.class));
    verify(proxyMock)
        .computeTradeDecisionsForTicker(
            eq(ticker), any(TradeDecisionIndicatorIds.class), any(LocalDate.class));
  }
}
