package com.alphaflow.engine.calculators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.calculators.dtos.Bucket;
import com.alphaflow.engine.calculators.dtos.ChartPatternMatch;
import com.alphaflow.engine.configs.MarketStructureConfig;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.engine.indicators.utils.IndicatorMath;
import com.alphaflow.engine.structure.DowAtrSwingDetector;
import com.alphaflow.engine.structure.DowTrendClassifier;
import com.alphaflow.engine.structure.MarketStructureLoader;
import com.alphaflow.engine.structure.PriceBarLoader;
import com.alphaflow.engine.structure.dtos.SwingPoint;
import com.alphaflow.fixtures.CsvFixtureLoader;
import com.alphaflow.persistence.entities.DailyChartPattern;
import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.DailyPrice;
import com.alphaflow.persistence.entities.DailySupportResistance;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyMarketStructure;
import com.alphaflow.persistence.entities.WeeklyPrice;
import com.alphaflow.persistence.entities.WeeklySupportResistance;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.repositories.DailyChartPatternRepository;
import com.alphaflow.persistence.repositories.DailyMarketStructureRepository;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.DailySupportResistanceRepository;
import com.alphaflow.persistence.repositories.TickerRepository;
import com.alphaflow.persistence.repositories.WeeklyChartPatternRepository;
import com.alphaflow.persistence.repositories.WeeklyMarketStructureRepository;
import com.alphaflow.persistence.repositories.WeeklyPriceRepository;
import com.alphaflow.persistence.repositories.WeeklySupportResistanceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Verifies exact numerical parity between persisted market structures consumed by {@link
 * SupportResistanceCalculator} and {@link ChartPatternCalculator} and direct in-memory computation
 * via {@link DowAtrSwingDetector} and {@link DowTrendClassifier}.
 */
class MarketStructureParityTest {

  private final DowAtrSwingDetector swingDetector = new DowAtrSwingDetector();
  private final DowTrendClassifier trendClassifier = new DowTrendClassifier();

  @Test
  void testDailyAndWeeklySupportResistanceAndChartPatternParityOnAaplFixtures() {
    Ticker ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").isActive(true).build();
    List<PriceBar> dailyBars = CsvFixtureLoader.load("fixtures/aapl_daily.csv").bars();
    List<PriceBar> weeklyBars = CsvFixtureLoader.load("fixtures/aapl_weekly.csv").bars();

    DailyPriceRepository dailyPriceRepo = mock(DailyPriceRepository.class);
    WeeklyPriceRepository weeklyPriceRepo = mock(WeeklyPriceRepository.class);
    DailyMarketStructureRepository dailyMsRepo = mock(DailyMarketStructureRepository.class);
    WeeklyMarketStructureRepository weeklyMsRepo = mock(WeeklyMarketStructureRepository.class);

    List<DailyPrice> dailyPrices =
        dailyBars.stream()
            .map(priceBar ->
                DailyPrice.builder()
                    .ticker(ticker)
                    .priceDate(priceBar.date())
                    .priceOpen(priceBar.open())
                    .priceHigh(priceBar.high())
                    .priceLow(priceBar.low())
                    .priceClose(priceBar.close())
                    .volume(priceBar.volume())
                    .build())
            .toList();
    List<WeeklyPrice> weeklyPrices =
        weeklyBars.stream()
            .map(priceBar ->
                WeeklyPrice.builder()
                    .ticker(ticker)
                    .priceDate(priceBar.date())
                    .priceOpen(priceBar.open())
                    .priceHigh(priceBar.high())
                    .priceLow(priceBar.low())
                    .priceClose(priceBar.close())
                    .volume(priceBar.volume())
                    .build())
            .toList();

    Map<LocalDate, DailyMarketStructure> dailyStore = new HashMap<>();
    Map<LocalDate, WeeklyMarketStructure> weeklyStore = new HashMap<>();

    when(dailyPriceRepo.findByTickerOrderByPriceDateAsc(ticker)).thenReturn(dailyPrices);
    when(weeklyPriceRepo.findByTickerOrderByPriceDateAsc(ticker)).thenReturn(weeklyPrices);
    when(dailyMsRepo.findByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            dailyStore.values().stream()
                .sorted(Comparator.comparing(DailyMarketStructure::getPriceDate))
                .toList());
    when(dailyMsRepo.findSwingsByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            dailyStore.values().stream()
                .filter(row -> row.getSwingType() != null)
                .sorted(Comparator.comparing(DailyMarketStructure::getPriceDate))
                .toList());
    when(dailyMsRepo.saveAll(anyList()))
        .thenAnswer(invocation -> {
          List<DailyMarketStructure> batch = invocation.getArgument(0);
          for (DailyMarketStructure row : batch) {
            dailyStore.put(row.getPriceDate(), row);
          }
          return batch;
        });

    when(weeklyMsRepo.findByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            weeklyStore.values().stream()
                .sorted(Comparator.comparing(WeeklyMarketStructure::getPriceDate))
                .toList());
    when(weeklyMsRepo.findSwingsByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            weeklyStore.values().stream()
                .filter(row -> row.getSwingType() != null)
                .sorted(Comparator.comparing(WeeklyMarketStructure::getPriceDate))
                .toList());
    when(weeklyMsRepo.saveAll(anyList()))
        .thenAnswer(invocation -> {
          List<WeeklyMarketStructure> batch = invocation.getArgument(0);
          for (WeeklyMarketStructure row : batch) {
            weeklyStore.put(row.getPriceDate(), row);
          }
          return batch;
        });

    // Step 1: Run MarketStructureCalculator for DAILY and WEEKLY.
    PriceBarLoader priceBarLoader = new PriceBarLoader(dailyPriceRepo, weeklyPriceRepo);
    MarketStructureCalculator marketStructureCalculator =
        new MarketStructureCalculator(
            priceBarLoader,
            dailyMsRepo,
            weeklyMsRepo,
            swingDetector,
            trendClassifier);
    marketStructureCalculator.computeMarketStructuresForTicker(ticker, Timeframe.DAILY);
    marketStructureCalculator.computeMarketStructuresForTicker(ticker, Timeframe.WEEKLY);

    assertEquals(dailyBars.size(), dailyStore.size());
    assertEquals(weeklyBars.size(), weeklyStore.size());

    // Step 2: Run SupportResistanceCalculator using persisted market structures.
    MarketStructureLoader marketStructureLoader =
        new MarketStructureLoader(dailyMsRepo, weeklyMsRepo);
    DailySupportResistanceRepository dailySrRepo = mock(DailySupportResistanceRepository.class);
    WeeklySupportResistanceRepository weeklySrRepo = mock(WeeklySupportResistanceRepository.class);
    TickerRepository tickerRepo = mock(TickerRepository.class);
    SupportResistanceCalculator srCalculator =
        new SupportResistanceCalculator(
            priceBarLoader,
            marketStructureLoader,
            dailySrRepo,
            weeklySrRepo,
            tickerRepo);
    srCalculator.computeSupportResistancesForTicker(ticker, Timeframe.DAILY, null);
    srCalculator.computeSupportResistancesForTicker(ticker, Timeframe.WEEKLY, null);

    // Direct in-memory baseline for S&R (DAILY & WEEKLY).
    List<BigDecimal> dailyAtr =
        IndicatorMath.calculateWilderAtrSeries(dailyBars, MarketStructureConfig.ATR_PERIOD);
    List<SwingPoint> directDailySwings =
        swingDetector.detectSwings(
            dailyBars,
            dailyAtr,
            MarketStructureConfig.ATR_PERIOD,
            MarketStructureConfig.SWING_ATR_MULTIPLIER);
    List<Bucket> expectedDailyBuckets = srCalculator.computeBuckets(dailyBars, directDailySwings);
    assertFalse(expectedDailyBuckets.isEmpty());

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<DailySupportResistance>> dailySrCaptor =
        ArgumentCaptor.forClass(List.class);
    org.mockito.Mockito.verify(dailySrRepo).saveAll(dailySrCaptor.capture());
    List<DailySupportResistance> persistedDailySr = dailySrCaptor.getValue();
    assertEquals(expectedDailyBuckets.size(), persistedDailySr.size());
    for (int i = 0; i < expectedDailyBuckets.size(); i++) {
      Bucket expected = expectedDailyBuckets.get(i);
      DailySupportResistance actual = persistedDailySr.get(i);
      assertEquals(0, expected.getBottom().compareTo(actual.getZoneBottom()));
      assertEquals(0, expected.getTop().compareTo(actual.getZoneTop()));
      assertEquals(expected.getTouchCount(), actual.getTouchCount());
      assertEquals(expected.getLevelType().name(), actual.getLevelType());
    }

    List<BigDecimal> weeklyAtr =
        IndicatorMath.calculateWilderAtrSeries(weeklyBars, MarketStructureConfig.ATR_PERIOD);
    List<SwingPoint> directWeeklySwings =
        swingDetector.detectSwings(
            weeklyBars,
            weeklyAtr,
            MarketStructureConfig.ATR_PERIOD,
            MarketStructureConfig.SWING_ATR_MULTIPLIER);
    List<Bucket> expectedWeeklyBuckets =
        srCalculator.computeBuckets(weeklyBars, directWeeklySwings);

    if (!expectedWeeklyBuckets.isEmpty()) {
      @SuppressWarnings("unchecked")
      ArgumentCaptor<List<WeeklySupportResistance>> weeklySrCaptor =
          ArgumentCaptor.forClass(List.class);
      org.mockito.Mockito.verify(weeklySrRepo).saveAll(weeklySrCaptor.capture());
      assertEquals(expectedWeeklyBuckets.size(), weeklySrCaptor.getValue().size());
    }

    // Step 3: Run ChartPatternCalculator using persisted market structures and verify parity.
    DailyChartPatternRepository dailyCpRepo = mock(DailyChartPatternRepository.class);
    WeeklyChartPatternRepository weeklyCpRepo = mock(WeeklyChartPatternRepository.class);
    ChartPatternCalculator cpCalculator =
        new ChartPatternCalculator(
            priceBarLoader,
            marketStructureLoader,
            dailyCpRepo,
            weeklyCpRepo,
            tickerRepo);
    cpCalculator.computeChartPatternsForTicker(ticker, Timeframe.DAILY, null);

    Map<LocalDate, DowTrend> directDailyTrends = new HashMap<>();
    for (int i = 0; i < directDailySwings.size(); i++) {
      directDailyTrends.put(
          directDailySwings.get(i).date(),
          trendClassifier.classifyPriorTrend(directDailySwings, i));
    }
    List<ChartPatternMatch> expectedDailyPatterns =
        cpCalculator.detectPatternsFromSwings(dailyBars, directDailySwings, directDailyTrends);

    List<DailyChartPattern> persistedDailyPatterns = new ArrayList<>();
    if (!expectedDailyPatterns.isEmpty()) {
      @SuppressWarnings("unchecked")
      ArgumentCaptor<List<DailyChartPattern>> dailyCpCaptor = ArgumentCaptor.forClass(List.class);
      org.mockito.Mockito.verify(dailyCpRepo).saveAll(dailyCpCaptor.capture());
      persistedDailyPatterns.addAll(dailyCpCaptor.getValue());
    }
    assertEquals(expectedDailyPatterns.size(), persistedDailyPatterns.size());
    for (int i = 0; i < expectedDailyPatterns.size(); i++) {
      ChartPatternMatch expected = expectedDailyPatterns.get(i);
      DailyChartPattern actual = persistedDailyPatterns.get(i);
      assertEquals(expected.patternType(), actual.getPatternType());
      assertEquals(expected.status(), actual.getStatus());
      assertEquals(expected.startDate(), actual.getStartDate());
      assertEquals(expected.endDate(), actual.getEndDate());
      assertEquals(0, expected.necklinePrice().compareTo(actual.getNecklinePrice()));
      assertEquals(0, expected.targetPrice().compareTo(actual.getTargetPrice()));
    }
  }
}
