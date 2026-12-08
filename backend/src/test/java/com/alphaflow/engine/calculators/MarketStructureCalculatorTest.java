package com.alphaflow.engine.calculators;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.configs.MarketStructureConfig;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.engine.structure.DowAtrSwingDetector;
import com.alphaflow.engine.structure.DowTrendClassifier;
import com.alphaflow.engine.structure.PriceBarLoader;
import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.DailyPrice;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyMarketStructure;
import com.alphaflow.persistence.entities.WeeklyPrice;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.enums.SwingType;
import com.alphaflow.persistence.repositories.DailyMarketStructureRepository;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.WeeklyMarketStructureRepository;
import com.alphaflow.persistence.repositories.WeeklyPriceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class MarketStructureCalculatorTest {

  private static final LocalDate DAILY_EPOCH = LocalDate.of(2026, 1, 1);
  private static final LocalDate WEEKLY_EPOCH = LocalDate.of(2025, 1, 6);

  private DailyPriceRepository dailyPriceRepository;
  private WeeklyPriceRepository weeklyPriceRepository;
  private DailyMarketStructureRepository dailyMarketStructureRepository;
  private WeeklyMarketStructureRepository weeklyMarketStructureRepository;
  private MarketStructureCalculator calculator;
  private Ticker ticker;

  @BeforeEach
  void setUp() {
    dailyPriceRepository = mock(DailyPriceRepository.class);
    weeklyPriceRepository = mock(WeeklyPriceRepository.class);
    dailyMarketStructureRepository = mock(DailyMarketStructureRepository.class);
    weeklyMarketStructureRepository = mock(WeeklyMarketStructureRepository.class);

    calculator =
        new MarketStructureCalculator(
            new PriceBarLoader(dailyPriceRepository, weeklyPriceRepository),
            dailyMarketStructureRepository,
            weeklyMarketStructureRepository,
            new DowAtrSwingDetector(),
            new DowTrendClassifier());

    ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").isActive(true).build();
  }

  private PriceBar bar(LocalDate date, int open, int high, int low, int close) {
    return new PriceBar(
        date,
        BigDecimal.valueOf(open),
        BigDecimal.valueOf(high),
        BigDecimal.valueOf(low),
        BigDecimal.valueOf(close),
        BigDecimal.valueOf(1000));
  }

  private void appendSeedBars(List<PriceBar> bars, LocalDate epoch, boolean weekly, int basePrice) {
    for (int i = 0; i < MarketStructureConfig.ATR_PERIOD; i++) {
      LocalDate date = weekly ? epoch.plusWeeks(bars.size()) : epoch.plusDays(bars.size());
      bars.add(bar(date, basePrice, basePrice + 5, basePrice - 5, basePrice));
    }
  }

  private void appendLeg(
      List<PriceBar> bars, LocalDate epoch, boolean weekly, int startPrice, int endPrice) {
    int current = startPrice;
    int step = (endPrice >= startPrice) ? 10 : -10;
    while (current != endPrice) {
      int next = current + step;
      if ((step > 0 && next > endPrice) || (step < 0 && next < endPrice)) {
        next = endPrice;
      }
      LocalDate date = weekly ? epoch.plusWeeks(bars.size()) : epoch.plusDays(bars.size());
      int high = Math.max(current, next);
      int low = Math.min(current, next);
      bars.add(bar(date, current, high, low, next));
      current = next;
    }
  }

  private List<PriceBar> buildUptrendBars(LocalDate epoch, boolean weekly) {
    List<PriceBar> bars = new ArrayList<>();
    appendSeedBars(bars, epoch, weekly, 100);
    // Swing High #1 = 130, Swing Low #1 = 100, Swing High #2 = 150, Swing Low #2 = 115, Rally = 160
    appendLeg(bars, epoch, weekly, 100, 130);
    appendLeg(bars, epoch, weekly, 130, 100);
    appendLeg(bars, epoch, weekly, 100, 150);
    appendLeg(bars, epoch, weekly, 150, 115);
    appendLeg(bars, epoch, weekly, 115, 160);
    appendLeg(bars, epoch, weekly, 160, 130);
    return bars;
  }

  private DailyPrice toDaily(PriceBar priceBar) {
    return DailyPrice.builder()
        .ticker(ticker)
        .priceDate(priceBar.date())
        .priceOpen(priceBar.open())
        .priceHigh(priceBar.high())
        .priceLow(priceBar.low())
        .priceClose(priceBar.close())
        .volume(priceBar.volume())
        .build();
  }

  private WeeklyPrice toWeekly(PriceBar priceBar) {
    return WeeklyPrice.builder()
        .ticker(ticker)
        .priceDate(priceBar.date())
        .priceOpen(priceBar.open())
        .priceHigh(priceBar.high())
        .priceLow(priceBar.low())
        .priceClose(priceBar.close())
        .volume(priceBar.volume())
        .build();
  }

  @Test
  void testGetJobNameAndShouldRun() {
    assertEquals(MarketStructureCalculator.JOB_NAME, calculator.getJobName());

    when(dailyMarketStructureRepository.hasPendingDailyMarketStructures()).thenReturn(true);
    when(weeklyMarketStructureRepository.hasPendingWeeklyMarketStructures()).thenReturn(false);

    assertTrue(calculator.shouldRun(Timeframe.DAILY));
    assertFalse(calculator.shouldRun(Timeframe.WEEKLY));
    assertThrows(IllegalArgumentException.class, () -> calculator.shouldRun(null));
  }

  @Test
  void testExecuteAndComputeUnsupportedTimeframeThrowFailFast() {
    assertThrows(IllegalArgumentException.class, () -> calculator.execute(null));
    assertThrows(
        IllegalArgumentException.class,
        () -> calculator.computeMarketStructuresForTicker(ticker, null));
  }

  @Test
  void testInitialDailyAndWeeklyPersistenceAndStrictIdempotency() {
    List<PriceBar> dailyBars = buildUptrendBars(DAILY_EPOCH, false);
    List<DailyPrice> dailyPrices = dailyBars.stream().map(this::toDaily).toList();
    Map<LocalDate, DailyMarketStructure> dailyStore = new HashMap<>();

    when(dailyMarketStructureRepository.findTickersWithPendingDailyMarketStructures())
        .thenReturn(List.of(ticker));
    when(dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker)).thenReturn(dailyPrices);
    when(dailyMarketStructureRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            dailyStore.values().stream()
                .sorted(Comparator.comparing(DailyMarketStructure::getPriceDate))
                .toList());
    when(dailyMarketStructureRepository.saveAll(anyList()))
        .thenAnswer(invocation -> {
          List<DailyMarketStructure> batch = invocation.getArgument(0);
          for (DailyMarketStructure row : batch) {
            dailyStore.put(row.getPriceDate(), row);
          }
          return batch;
        });

    calculator.execute(Timeframe.DAILY);

    assertEquals(dailyBars.size(), dailyStore.size());
    List<DailyMarketStructure> dailySwings =
        dailyStore.values().stream().filter(row -> row.getSwingType() != null).toList();
    assertTrue(dailySwings.size() >= 4);
    for (DailyMarketStructure swingRow : dailySwings) {
      assertNotNull(swingRow.getSwingPrice());
      assertNotNull(swingRow.getAtrAtSwing());
      assertNotNull(swingRow.getSwingConfirmedDate());
      assertFalse(swingRow.getSwingConfirmedDate().isBefore(swingRow.getPriceDate()));
    }
    assertEquals(DowTrend.UPTREND, dailyStore.get(dailyBars.getLast().date()).getTrend());

    // Re-running on identical daily data produces zero writes and identical state.
    calculator.execute(Timeframe.DAILY);
    verify(dailyMarketStructureRepository, times(1)).saveAll(anyList());

    // Weekly initial run and idempotent second run.
    List<PriceBar> weeklyBars = buildUptrendBars(WEEKLY_EPOCH, true);
    List<WeeklyPrice> weeklyPrices = weeklyBars.stream().map(this::toWeekly).toList();
    Map<LocalDate, WeeklyMarketStructure> weeklyStore = new HashMap<>();

    when(weeklyMarketStructureRepository.findTickersWithPendingWeeklyMarketStructures())
        .thenReturn(List.of(ticker));
    when(weeklyPriceRepository.findByTickerOrderByPriceDateAsc(ticker)).thenReturn(weeklyPrices);
    when(weeklyMarketStructureRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            weeklyStore.values().stream()
                .sorted(Comparator.comparing(WeeklyMarketStructure::getPriceDate))
                .toList());
    when(weeklyMarketStructureRepository.saveAll(anyList()))
        .thenAnswer(invocation -> {
          List<WeeklyMarketStructure> batch = invocation.getArgument(0);
          for (WeeklyMarketStructure row : batch) {
            weeklyStore.put(row.getPriceDate(), row);
          }
          return batch;
        });

    calculator.execute(Timeframe.WEEKLY);
    assertEquals(weeklyBars.size(), weeklyStore.size());
    assertEquals(DowTrend.UPTREND, weeklyStore.get(weeklyBars.getLast().date()).getTrend());

    calculator.execute(Timeframe.WEEKLY);
    verify(weeklyMarketStructureRepository, times(1)).saveAll(anyList());
  }

  @Test
  void testIncrementalDailyRunBackfillsPivotWithoutRepaintingHistoricalTrend() {
    List<PriceBar> fullBars = buildUptrendBars(DAILY_EPOCH, false);
    // Find the last confirmed swing so we can split right before its confirmation bar.
    DowAtrSwingDetector detector = new DowAtrSwingDetector();
    var fullAtr =
        com.alphaflow.engine.indicators.utils.IndicatorMath.calculateWilderAtrSeries(
            fullBars, MarketStructureConfig.ATR_PERIOD);
    var fullSwings =
        detector.detectSwings(
            fullBars,
            fullAtr,
            MarketStructureConfig.ATR_PERIOD,
            MarketStructureConfig.SWING_ATR_MULTIPLIER);
    var lastSwing = fullSwings.getLast();
    int confirmIndex = -1;
    for (int i = 0; i < fullBars.size(); i++) {
      if (fullBars.get(i).date().equals(lastSwing.confirmationDate())) {
        confirmIndex = i;
        break;
      }
    }
    assertTrue(confirmIndex > lastSwing.barIndex());

    List<PriceBar> prefixBars = fullBars.subList(0, confirmIndex);
    Map<LocalDate, DailyMarketStructure> dailyStore = new HashMap<>();

    when(dailyMarketStructureRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            dailyStore.values().stream()
                .sorted(Comparator.comparing(DailyMarketStructure::getPriceDate))
                .toList());
    when(dailyMarketStructureRepository.saveAll(anyList()))
        .thenAnswer(invocation -> {
          List<DailyMarketStructure> batch = invocation.getArgument(0);
          for (DailyMarketStructure row : batch) {
            dailyStore.put(row.getPriceDate(), row);
          }
          return batch;
        });

    // Run 1: Up to date D (one bar before confirmation of lastSwing).
    when(dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenReturn(prefixBars.stream().map(this::toDaily).toList());
    calculator.computeMarketStructuresForTicker(ticker, Timeframe.DAILY);

    DailyMarketStructure pivotRowBefore = dailyStore.get(lastSwing.date());
    assertNotNull(pivotRowBefore);
    assertNull(pivotRowBefore.getSwingType());
    DowTrend historicalTrendAtPivot = pivotRowBefore.getTrend();

    // Run 2: Bar D+1 arrives and confirms pivot at T_p < D+1.
    List<PriceBar> extendedBars = fullBars.subList(0, confirmIndex + 1);
    when(dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenReturn(extendedBars.stream().map(this::toDaily).toList());
    calculator.computeMarketStructuresForTicker(ticker, Timeframe.DAILY);

    DailyMarketStructure pivotRowAfter = dailyStore.get(lastSwing.date());
    assertEquals(historicalTrendAtPivot, pivotRowAfter.getTrend());
    assertEquals(lastSwing.type(), pivotRowAfter.getSwingType());
    assertEquals(lastSwing.confirmationDate(), pivotRowAfter.getSwingConfirmedDate());
    assertNotNull(dailyStore.get(lastSwing.confirmationDate()));
  }

  @Test
  void testWeeklyInProgressMidWeekRefreshUpdatesTrendAndClearsStalePivots() {
    List<PriceBar> weeklyBars = buildUptrendBars(WEEKLY_EPOCH, true);

    // Seed existing rows where latest week has stale SIDEWAYS trend and an earlier non-swing row
    // has a stale provisional pivot marker, plus swing rows with altered price/atr/confirmDate.
    Map<LocalDate, WeeklyMarketStructure> weeklyStore = new HashMap<>();
    for (PriceBar priceBar : weeklyBars) {
      weeklyStore.put(
          priceBar.date(),
          WeeklyMarketStructure.builder()
              .ticker(ticker)
              .priceDate(priceBar.date())
              .trend(DowTrend.SIDEWAYS)
              .build());
    }
    // Add a stale provisional pivot on bar 0 (which is never a swing).
    final LocalDate latestWeek = weeklyBars.getLast().date();
    WeeklyMarketStructure stalePivotRow = weeklyStore.get(weeklyBars.getFirst().date());
    stalePivotRow.setSwingType(SwingType.HIGH);
    stalePivotRow.setSwingPrice(new BigDecimal("999.0000"));
    stalePivotRow.setAtrAtSwing(new BigDecimal("10.0000"));
    stalePivotRow.setSwingConfirmedDate(latestWeek);

    List<WeeklyPrice> weeklyPrices = weeklyBars.stream().map(this::toWeekly).toList();
    when(weeklyPriceRepository.findByTickerOrderByPriceDateAsc(ticker)).thenReturn(weeklyPrices);
    when(weeklyMarketStructureRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenAnswer(invocation ->
            weeklyStore.values().stream()
                .sorted(Comparator.comparing(WeeklyMarketStructure::getPriceDate))
                .toList());
    when(weeklyMarketStructureRepository.saveAll(anyList()))
        .thenAnswer(invocation -> {
          List<WeeklyMarketStructure> batch = invocation.getArgument(0);
          for (WeeklyMarketStructure row : batch) {
            weeklyStore.put(row.getPriceDate(), row);
          }
          return batch;
        });

    calculator.computeMarketStructuresForTicker(ticker, Timeframe.WEEKLY);

    // Latest week trend refreshed to UPTREND; stale provisional pivot cleared cleanly.
    assertEquals(DowTrend.UPTREND, weeklyStore.get(latestWeek).getTrend());
    assertNull(stalePivotRow.getSwingType());
    assertNull(stalePivotRow.getSwingPrice());
    assertNull(stalePivotRow.getAtrAtSwing());
    assertNull(stalePivotRow.getSwingConfirmedDate());

    // Mutate individual swing fields on existing rows to cover every branch of hasSwingChanged.
    List<WeeklyMarketStructure> swingRows =
        weeklyStore.values().stream().filter(row -> row.getSwingType() != null).toList();
    assertTrue(swingRows.size() >= 4);
    swingRows.get(0).setSwingPrice(swingRows.get(0).getSwingPrice().add(BigDecimal.ONE));
    swingRows.get(1).setAtrAtSwing(swingRows.get(1).getAtrAtSwing().add(BigDecimal.ONE));
    swingRows.get(2).setSwingConfirmedDate(swingRows.get(2).getSwingConfirmedDate().plusDays(1));
    swingRows
        .get(3)
        .setSwingType(
            swingRows.get(3).getSwingType() == SwingType.HIGH ? SwingType.LOW : SwingType.HIGH);

    calculator.computeMarketStructuresForTicker(ticker, Timeframe.WEEKLY);

    // Next run with no mutations should be completely idempotent (no additional saveAll).
    calculator.computeMarketStructuresForTicker(ticker, Timeframe.WEEKLY);
    verify(weeklyMarketStructureRepository, times(2)).saveAll(anyList());
  }

  @Test
  void testInsufficientBarsSkippedAndPerTickerFailureIsolated() {
    Ticker failingTicker = Ticker.builder().tickerId(2L).tickerSymbol("ERR").isActive(true).build();
    List<DailyPrice> shortPrices = new ArrayList<>();
    for (int i = 0; i < MarketStructureConfig.ATR_PERIOD; i++) {
      shortPrices.add(toDaily(bar(DAILY_EPOCH.plusDays(i), 100, 105, 95, 100)));
    }

    when(dailyMarketStructureRepository.findTickersWithPendingDailyMarketStructures())
        .thenReturn(List.of(failingTicker, ticker));
    when(dailyPriceRepository.findByTickerOrderByPriceDateAsc(failingTicker))
        .thenThrow(new RuntimeException("Simulated DB failure"));
    when(dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker)).thenReturn(shortPrices);

    calculator.execute(Timeframe.DAILY);

    verify(dailyPriceRepository).findByTickerOrderByPriceDateAsc(failingTicker);
    verify(dailyPriceRepository).findByTickerOrderByPriceDateAsc(ticker);
    verify(dailyMarketStructureRepository, never()).saveAll(any());
  }

  @Test
  void testSelfProxyUsedWhenInjected() {
    MarketStructureCalculator mockProxy = mock(MarketStructureCalculator.class);
    ReflectionTestUtils.setField(calculator, "selfProxy", mockProxy);

    when(dailyMarketStructureRepository.findTickersWithPendingDailyMarketStructures())
        .thenReturn(List.of(ticker));

    calculator.execute(Timeframe.DAILY);

    verify(mockProxy).computeMarketStructuresForTicker(ticker, Timeframe.DAILY);
  }
}
