package com.alphaflow.engine.structure;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.WeeklyPriceRepository;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Shared loader that fetches chronologically ordered OHLCV {@link PriceBar} series for a ticker
 * across daily and weekly timeframes.
 */
@Component
@Slf4j
public class PriceBarLoader {

  private final DailyPriceRepository dailyPriceRepository;
  private final WeeklyPriceRepository weeklyPriceRepository;

  public PriceBarLoader(
      DailyPriceRepository dailyPriceRepository, WeeklyPriceRepository weeklyPriceRepository) {
    this.dailyPriceRepository = dailyPriceRepository;
    this.weeklyPriceRepository = weeklyPriceRepository;
  }

  /**
   * Loads chronologically ordered OHLCV bars for the requested ticker and timeframe.
   *
   * @param ticker target ticker entity
   * @param timeframe target market timeframe
   * @return chronologically ordered list of {@link PriceBar} records
   * @throws IllegalArgumentException if {@code timeframe} is null or unsupported
   */
  public List<PriceBar> loadBars(Ticker ticker, Timeframe timeframe) {
    if (timeframe == Timeframe.DAILY) {
      return dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker).stream()
          .map(PriceBar::from)
          .toList();
    } else if (timeframe == Timeframe.WEEKLY) {
      return weeklyPriceRepository.findByTickerOrderByPriceDateAsc(ticker).stream()
          .map(PriceBar::from)
          .toList();
    } else {
      log.error("Unsupported timeframe for loading price bars: {}", timeframe);
      throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }
  }
}
