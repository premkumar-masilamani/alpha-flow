package com.alphaflow.engine.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.engine.structure.dtos.MarketStructureSnapshot;
import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyMarketStructure;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.enums.SwingType;
import com.alphaflow.persistence.repositories.DailyMarketStructureRepository;
import com.alphaflow.persistence.repositories.WeeklyMarketStructureRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MarketStructureLoaderTest {

  private static final LocalDate DAY_1 = LocalDate.of(2026, 1, 2);
  private static final LocalDate DAY_2 = LocalDate.of(2026, 1, 3);
  private static final LocalDate ORPHAN_DATE = LocalDate.of(2025, 12, 1);

  private DailyMarketStructureRepository dailyMarketStructureRepository;
  private WeeklyMarketStructureRepository weeklyMarketStructureRepository;
  private MarketStructureLoader loader;
  private Ticker ticker;
  private List<PriceBar> bars;

  @BeforeEach
  void setUp() {
    dailyMarketStructureRepository = mock(DailyMarketStructureRepository.class);
    weeklyMarketStructureRepository = mock(WeeklyMarketStructureRepository.class);
    loader =
        new MarketStructureLoader(dailyMarketStructureRepository, weeklyMarketStructureRepository);
    ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").isActive(true).build();
    bars =
        List.of(
            new PriceBar(
                DAY_1,
                BigDecimal.valueOf(100),
                BigDecimal.valueOf(110),
                BigDecimal.valueOf(95),
                BigDecimal.valueOf(105),
                BigDecimal.TEN),
            new PriceBar(
                DAY_2,
                BigDecimal.valueOf(105),
                BigDecimal.valueOf(112),
                BigDecimal.valueOf(90),
                BigDecimal.valueOf(92),
                BigDecimal.TEN));
  }

  @Test
  void testLoadDailyMarketStructureMapsMatchedSwingsAndIgnoresOrphans() {
    DailyMarketStructure matched =
        DailyMarketStructure.builder()
            .ticker(ticker)
            .priceDate(DAY_1)
            .trend(DowTrend.UPTREND)
            .swingType(SwingType.HIGH)
            .swingPrice(BigDecimal.valueOf(110))
            .atrAtSwing(BigDecimal.valueOf(5))
            .swingConfirmedDate(DAY_2)
            .build();
    DailyMarketStructure orphan =
        DailyMarketStructure.builder()
            .ticker(ticker)
            .priceDate(ORPHAN_DATE)
            .trend(DowTrend.SIDEWAYS)
            .swingType(SwingType.LOW)
            .swingPrice(BigDecimal.valueOf(80))
            .atrAtSwing(BigDecimal.valueOf(5))
            .swingConfirmedDate(DAY_1)
            .build();
    when(dailyMarketStructureRepository.findSwingsByTickerOrderByPriceDateAsc(ticker))
        .thenReturn(List.of(orphan, matched));

    MarketStructureSnapshot snapshot = loader.loadMarketStructure(ticker, Timeframe.DAILY, bars);

    assertEquals(1, snapshot.swings().size());
    assertEquals(0, snapshot.swings().getFirst().barIndex());
    assertEquals(SwingType.HIGH, snapshot.swings().getFirst().type());
    assertEquals(DowTrend.UPTREND, snapshot.trendsByDate().get(DAY_1));
  }

  @Test
  void testLoadWeeklyMarketStructureMapsMatchedSwingsAndIgnoresOrphans() {
    WeeklyMarketStructure matched =
        WeeklyMarketStructure.builder()
            .ticker(ticker)
            .priceDate(DAY_2)
            .trend(DowTrend.DOWNTREND)
            .swingType(SwingType.LOW)
            .swingPrice(BigDecimal.valueOf(90))
            .atrAtSwing(BigDecimal.valueOf(6))
            .swingConfirmedDate(DAY_2.plusWeeks(1))
            .build();
    WeeklyMarketStructure orphan =
        WeeklyMarketStructure.builder()
            .ticker(ticker)
            .priceDate(ORPHAN_DATE)
            .trend(DowTrend.SIDEWAYS)
            .swingType(SwingType.HIGH)
            .swingPrice(BigDecimal.valueOf(150))
            .atrAtSwing(BigDecimal.valueOf(6))
            .swingConfirmedDate(DAY_1)
            .build();
    when(weeklyMarketStructureRepository.findSwingsByTickerOrderByPriceDateAsc(ticker))
        .thenReturn(List.of(orphan, matched));

    MarketStructureSnapshot snapshot = loader.loadMarketStructure(ticker, Timeframe.WEEKLY, bars);

    assertEquals(1, snapshot.swings().size());
    assertEquals(1, snapshot.swings().getFirst().barIndex());
    assertEquals(SwingType.LOW, snapshot.swings().getFirst().type());
    assertEquals(DowTrend.DOWNTREND, snapshot.trendsByDate().get(DAY_2));
  }

  @Test
  void testLoadMarketStructureUnsupportedTimeframeThrows() {
    assertThrows(
        IllegalArgumentException.class, () -> loader.loadMarketStructure(ticker, null, bars));
  }
}
