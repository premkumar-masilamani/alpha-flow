package com.alphaflow.engine.structure;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.engine.structure.dtos.MarketStructureSnapshot;
import com.alphaflow.engine.structure.dtos.SwingPoint;
import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyMarketStructure;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.repositories.DailyMarketStructureRepository;
import com.alphaflow.persistence.repositories.WeeklyMarketStructureRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Shared loader that reads persisted confirmed Dow-ATR swing pivots and point-in-time Dow Theory
 * trends from {@code daily_market_structures} or {@code weekly_market_structures} and maps each
 * pivot date to its bar index in the loaded price series.
 */
@Component
@Slf4j
public class MarketStructureLoader {

  private final DailyMarketStructureRepository dailyMarketStructureRepository;
  private final WeeklyMarketStructureRepository weeklyMarketStructureRepository;

  public MarketStructureLoader(
      DailyMarketStructureRepository dailyMarketStructureRepository,
      WeeklyMarketStructureRepository weeklyMarketStructureRepository) {
    this.dailyMarketStructureRepository = dailyMarketStructureRepository;
    this.weeklyMarketStructureRepository = weeklyMarketStructureRepository;
  }

  /**
   * Loads persisted confirmed swings and pivot-date trends for the given ticker and timeframe.
   *
   * @param ticker target ticker entity
   * @param timeframe target market timeframe
   * @param bars chronologically ordered OHLCV bars used to resolve each swing's bar index
   * @return immutable {@link MarketStructureSnapshot} containing swings and pivot-date trends
   * @throws IllegalArgumentException if {@code timeframe} is null or unsupported
   */
  public MarketStructureSnapshot loadMarketStructure(
      Ticker ticker, Timeframe timeframe, List<PriceBar> bars) {
    Map<LocalDate, Integer> barIndexByDate = new HashMap<>(bars.size());
    for (int i = 0; i < bars.size(); i++) {
      barIndexByDate.put(bars.get(i).date(), i);
    }

    List<SwingPoint> swings = new ArrayList<>();
    Map<LocalDate, DowTrend> trendsByDate = new HashMap<>();

    if (timeframe == Timeframe.DAILY) {
      for (DailyMarketStructure structure :
          dailyMarketStructureRepository.findSwingsByTickerOrderByPriceDateAsc(ticker)) {
        Integer barIndex = barIndexByDate.get(structure.getPriceDate());
        if (barIndex != null) {
          swings.add(
              new SwingPoint(
                  barIndex,
                  structure.getPriceDate(),
                  structure.getSwingPrice(),
                  structure.getSwingType(),
                  structure.getAtrAtSwing(),
                  structure.getSwingConfirmedDate()));
          trendsByDate.put(structure.getPriceDate(), structure.getTrend());
        }
      }
    } else if (timeframe == Timeframe.WEEKLY) {
      for (WeeklyMarketStructure structure :
          weeklyMarketStructureRepository.findSwingsByTickerOrderByPriceDateAsc(ticker)) {
        Integer barIndex = barIndexByDate.get(structure.getPriceDate());
        if (barIndex != null) {
          swings.add(
              new SwingPoint(
                  barIndex,
                  structure.getPriceDate(),
                  structure.getSwingPrice(),
                  structure.getSwingType(),
                  structure.getAtrAtSwing(),
                  structure.getSwingConfirmedDate()));
          trendsByDate.put(structure.getPriceDate(), structure.getTrend());
        }
      }
    } else {
      log.error("Unsupported timeframe for loading market structure: {}", timeframe);
      throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }

    return new MarketStructureSnapshot(List.copyOf(swings), Map.copyOf(trendsByDate));
  }
}
