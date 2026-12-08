package com.alphaflow.engine.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.persistence.entities.DailyPrice;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyPrice;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.WeeklyPriceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PriceBarLoaderTest {

  private DailyPriceRepository dailyPriceRepository;
  private WeeklyPriceRepository weeklyPriceRepository;
  private PriceBarLoader loader;
  private Ticker ticker;

  @BeforeEach
  void setUp() {
    dailyPriceRepository = mock(DailyPriceRepository.class);
    weeklyPriceRepository = mock(WeeklyPriceRepository.class);
    loader = new PriceBarLoader(dailyPriceRepository, weeklyPriceRepository);
    ticker = Ticker.builder().tickerId(1L).tickerSymbol("AAPL").isActive(true).build();
  }

  @Test
  void testLoadDailyBars() {
    LocalDate date = LocalDate.of(2026, 1, 2);
    DailyPrice dailyPrice =
        DailyPrice.builder()
            .ticker(ticker)
            .priceDate(date)
            .priceOpen(BigDecimal.valueOf(100))
            .priceHigh(BigDecimal.valueOf(105))
            .priceLow(BigDecimal.valueOf(99))
            .priceClose(BigDecimal.valueOf(104))
            .volume(BigDecimal.valueOf(1000))
            .build();
    when(dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenReturn(List.of(dailyPrice));

    List<PriceBar> bars = loader.loadBars(ticker, Timeframe.DAILY);

    assertEquals(1, bars.size());
    assertEquals(date, bars.getFirst().date());
    assertEquals(0, BigDecimal.valueOf(104).compareTo(bars.getFirst().close()));
    verify(dailyPriceRepository).findByTickerOrderByPriceDateAsc(ticker);
  }

  @Test
  void testLoadWeeklyBars() {
    LocalDate date = LocalDate.of(2026, 1, 5);
    WeeklyPrice weeklyPrice =
        WeeklyPrice.builder()
            .ticker(ticker)
            .priceDate(date)
            .priceOpen(BigDecimal.valueOf(100))
            .priceHigh(BigDecimal.valueOf(110))
            .priceLow(BigDecimal.valueOf(98))
            .priceClose(BigDecimal.valueOf(108))
            .volume(BigDecimal.valueOf(5000))
            .build();
    when(weeklyPriceRepository.findByTickerOrderByPriceDateAsc(ticker))
        .thenReturn(List.of(weeklyPrice));

    List<PriceBar> bars = loader.loadBars(ticker, Timeframe.WEEKLY);

    assertEquals(1, bars.size());
    assertEquals(date, bars.getFirst().date());
    assertEquals(0, BigDecimal.valueOf(108).compareTo(bars.getFirst().close()));
    verify(weeklyPriceRepository).findByTickerOrderByPriceDateAsc(ticker);
  }

  @Test
  void testLoadBarsUnsupportedTimeframeThrows() {
    assertThrows(IllegalArgumentException.class, () -> loader.loadBars(ticker, null));
  }
}
