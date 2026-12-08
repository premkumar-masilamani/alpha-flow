package com.alphaflow.engine.calculators;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.configs.MarketStructureConfig;
import com.alphaflow.engine.indicators.dtos.PriceBar;
import com.alphaflow.engine.indicators.utils.IndicatorMath;
import com.alphaflow.engine.pipeline.PipelineJob;
import com.alphaflow.engine.structure.DowAtrSwingDetector;
import com.alphaflow.engine.structure.DowTrendClassifier;
import com.alphaflow.engine.structure.dtos.SwingPoint;
import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyMarketStructure;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.enums.SwingType;
import com.alphaflow.persistence.repositories.DailyMarketStructureRepository;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.WeeklyMarketStructureRepository;
import com.alphaflow.persistence.repositories.WeeklyPriceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Computes and persists idempotent, non-repainting Dow-ATR swing pivots and point-in-time Dow
 * Theory market trends across daily and weekly timeframes.
 */
@Component
@Slf4j
public class MarketStructureCalculator implements PipelineJob {

  public static final String JOB_NAME = "CALCULATE_MARKET_STRUCTURE";

  private final DailyPriceRepository dailyPriceRepository;
  private final WeeklyPriceRepository weeklyPriceRepository;
  private final DailyMarketStructureRepository dailyMarketStructureRepository;
  private final WeeklyMarketStructureRepository weeklyMarketStructureRepository;
  private final DowAtrSwingDetector dowAtrSwingDetector;
  private final DowTrendClassifier dowTrendClassifier;

  @Autowired @Lazy private MarketStructureCalculator selfProxy;

  public MarketStructureCalculator(
      DailyPriceRepository dailyPriceRepository,
      WeeklyPriceRepository weeklyPriceRepository,
      DailyMarketStructureRepository dailyMarketStructureRepository,
      WeeklyMarketStructureRepository weeklyMarketStructureRepository,
      DowAtrSwingDetector dowAtrSwingDetector,
      DowTrendClassifier dowTrendClassifier) {
    this.dailyPriceRepository = dailyPriceRepository;
    this.weeklyPriceRepository = weeklyPriceRepository;
    this.dailyMarketStructureRepository = dailyMarketStructureRepository;
    this.weeklyMarketStructureRepository = weeklyMarketStructureRepository;
    this.dowAtrSwingDetector = dowAtrSwingDetector;
    this.dowTrendClassifier = dowTrendClassifier;
  }

  @Override
  public String getJobName() {
    return JOB_NAME;
  }

  @Override
  public boolean shouldRun(Timeframe timeframe) {
    if (timeframe == Timeframe.DAILY) {
      return dailyMarketStructureRepository.hasPendingDailyMarketStructures();
    } else if (timeframe == Timeframe.WEEKLY) {
      return weeklyMarketStructureRepository.hasPendingWeeklyMarketStructures();
    } else {
      log.error("Unsupported timeframe for market structure shouldRun: {}", timeframe);
      throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }
  }

  @Override
  public void execute(Timeframe timeframe) {
    List<Ticker> targetTickers;
    if (timeframe == Timeframe.DAILY) {
      targetTickers = dailyMarketStructureRepository.findTickersWithPendingDailyMarketStructures();
    } else if (timeframe == Timeframe.WEEKLY) {
      targetTickers =
          weeklyMarketStructureRepository.findTickersWithPendingWeeklyMarketStructures();
    } else {
      log.error("Unsupported timeframe for market structure computation: {}", timeframe);
      throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }

    log.info("Computing {} market structures...", timeframe);
    log.info(
        "Found {} tickers to process for {} market structures.", targetTickers.size(), timeframe);

    MarketStructureCalculator proxy = (selfProxy != null) ? selfProxy : this;

    for (Ticker ticker : targetTickers) {
      try {
        proxy.computeMarketStructuresForTicker(ticker, timeframe);
      } catch (Exception exception) {
        log.error(
            "Failed to compute {} market structures for ticker {}: {}",
            timeframe,
            ticker.getTickerSymbol(),
            exception.getMessage(),
            exception);
      }
    }
    log.info("{} market structures computation completed.", timeframe);
  }

  /**
   * Computes and reconciles persisted market structures for a single ticker inside an isolated
   * transaction.
   *
   * @param ticker target ticker entity
   * @param timeframe target market timeframe
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void computeMarketStructuresForTicker(Ticker ticker, Timeframe timeframe) {
    List<PriceBar> bars = loadBars(ticker, timeframe);
    if (bars.size() > MarketStructureConfig.ATR_PERIOD) {
      List<BigDecimal> atrSeries =
          IndicatorMath.calculateWilderAtrSeries(bars, MarketStructureConfig.ATR_PERIOD);
      List<SwingPoint> swings =
          dowAtrSwingDetector.detectSwings(
              bars,
              atrSeries,
              MarketStructureConfig.ATR_PERIOD,
              MarketStructureConfig.SWING_ATR_MULTIPLIER);

      Map<LocalDate, SwingPoint> swingByDate = new HashMap<>(swings.size());
      for (SwingPoint swing : swings) {
        swingByDate.put(swing.date(), swing);
      }

      if (timeframe == Timeframe.DAILY) {
        reconcileDailyStructures(ticker, bars, swings, swingByDate);
      } else {
        reconcileWeeklyStructures(ticker, bars, swings, swingByDate);
      }
    } else {
      log.debug(
          "Ticker {}: Insufficient {} bars ({} <= {}) for market structure calculation.",
          ticker.getTickerSymbol(),
          timeframe,
          bars.size(),
          MarketStructureConfig.ATR_PERIOD);
    }
  }

  private void reconcileDailyStructures(
      Ticker ticker,
      List<PriceBar> bars,
      List<SwingPoint> swings,
      Map<LocalDate, SwingPoint> swingByDate) {
    List<DailyMarketStructure> existingRows =
        dailyMarketStructureRepository.findByTickerOrderByPriceDateAsc(ticker);
    Map<LocalDate, DailyMarketStructure> existingByDate = new HashMap<>(existingRows.size());
    for (DailyMarketStructure existingRow : existingRows) {
      existingByDate.put(existingRow.getPriceDate(), existingRow);
    }

    List<DailyMarketStructure> toSave = new ArrayList<>();
    int insertedCount = 0;
    int updatedSwingCount = 0;
    int confirmedCount = 0;

    for (PriceBar bar : bars) {
      LocalDate priceDate = bar.date();
      while (confirmedCount < swings.size()
          && !swings.get(confirmedCount).confirmationDate().isAfter(priceDate)) {
        confirmedCount++;
      }
      DowTrend trend = dowTrendClassifier.classifyPriorTrend(swings, confirmedCount);
      SwingPoint swing = swingByDate.get(priceDate);
      DailyMarketStructure existing = existingByDate.get(priceDate);

      if (existing == null) {
        DailyMarketStructure created =
            DailyMarketStructure.builder().ticker(ticker).priceDate(priceDate).trend(trend).build();
        applyDailySwingFields(created, swing);
        toSave.add(created);
        insertedCount++;
      } else if (hasSwingChanged(
          existing.getSwingType(),
          existing.getSwingPrice(),
          existing.getAtrAtSwing(),
          existing.getSwingConfirmedDate(),
          swing)) {
        applyDailySwingFields(existing, swing);
        toSave.add(existing);
        updatedSwingCount++;
      }
    }

    if (!toSave.isEmpty()) {
      dailyMarketStructureRepository.saveAll(toSave);
      log.info(
          "Saved {} daily market structure rows for ticker {} (inserted={}, updatedSwings={}).",
          toSave.size(),
          ticker.getTickerSymbol(),
          insertedCount,
          updatedSwingCount);
    } else {
      log.debug(
          "Daily market structures already up to date for ticker {}.", ticker.getTickerSymbol());
    }
  }

  private void reconcileWeeklyStructures(
      Ticker ticker,
      List<PriceBar> bars,
      List<SwingPoint> swings,
      Map<LocalDate, SwingPoint> swingByDate) {
    List<WeeklyMarketStructure> existingRows =
        weeklyMarketStructureRepository.findByTickerOrderByPriceDateAsc(ticker);
    Map<LocalDate, WeeklyMarketStructure> existingByDate = new HashMap<>(existingRows.size());
    for (WeeklyMarketStructure existingRow : existingRows) {
      existingByDate.put(existingRow.getPriceDate(), existingRow);
    }

    LocalDate latestPriceDate = bars.getLast().date();
    List<WeeklyMarketStructure> toSave = new ArrayList<>();
    int insertedCount = 0;
    int updatedSwingCount = 0;
    int confirmedCount = 0;

    for (PriceBar bar : bars) {
      LocalDate priceDate = bar.date();
      while (confirmedCount < swings.size()
          && !swings.get(confirmedCount).confirmationDate().isAfter(priceDate)) {
        confirmedCount++;
      }
      DowTrend trend = dowTrendClassifier.classifyPriorTrend(swings, confirmedCount);
      SwingPoint swing = swingByDate.get(priceDate);
      WeeklyMarketStructure existing = existingByDate.get(priceDate);

      if (existing == null) {
        WeeklyMarketStructure created =
            WeeklyMarketStructure.builder()
                .ticker(ticker)
                .priceDate(priceDate)
                .trend(trend)
                .build();
        applyWeeklySwingFields(created, swing);
        toSave.add(created);
        insertedCount++;
      } else {
        boolean trendChanged = priceDate.equals(latestPriceDate) && existing.getTrend() != trend;
        boolean swingChanged =
            hasSwingChanged(
                existing.getSwingType(),
                existing.getSwingPrice(),
                existing.getAtrAtSwing(),
                existing.getSwingConfirmedDate(),
                swing);
        if (trendChanged || swingChanged) {
          if (trendChanged) {
            existing.setTrend(trend);
          }
          if (swingChanged) {
            applyWeeklySwingFields(existing, swing);
            updatedSwingCount++;
          }
          toSave.add(existing);
        }
      }
    }

    if (!toSave.isEmpty()) {
      weeklyMarketStructureRepository.saveAll(toSave);
      log.info(
          "Saved {} weekly market structure rows for ticker {} (inserted={}, updatedSwings={}).",
          toSave.size(),
          ticker.getTickerSymbol(),
          insertedCount,
          updatedSwingCount);
    } else {
      log.debug(
          "Weekly market structures already up to date for ticker {}.", ticker.getTickerSymbol());
    }
  }

  private void applyDailySwingFields(DailyMarketStructure entity, SwingPoint swing) {
    if (swing != null) {
      entity.setSwingType(swing.type());
      entity.setSwingPrice(IndicatorMath.publish(swing.price()));
      entity.setAtrAtSwing(IndicatorMath.publish(swing.atrAtSwing()));
      entity.setSwingConfirmedDate(swing.confirmationDate());
    } else {
      entity.setSwingType(null);
      entity.setSwingPrice(null);
      entity.setAtrAtSwing(null);
      entity.setSwingConfirmedDate(null);
    }
  }

  private void applyWeeklySwingFields(WeeklyMarketStructure entity, SwingPoint swing) {
    if (swing != null) {
      entity.setSwingType(swing.type());
      entity.setSwingPrice(IndicatorMath.publish(swing.price()));
      entity.setAtrAtSwing(IndicatorMath.publish(swing.atrAtSwing()));
      entity.setSwingConfirmedDate(swing.confirmationDate());
    } else {
      entity.setSwingType(null);
      entity.setSwingPrice(null);
      entity.setAtrAtSwing(null);
      entity.setSwingConfirmedDate(null);
    }
  }

  private boolean hasSwingChanged(
      SwingType existingType,
      BigDecimal existingPrice,
      BigDecimal existingAtr,
      LocalDate existingConfirmedDate,
      SwingPoint computedSwing) {
    if (computedSwing != null) {
      BigDecimal publishedPrice = IndicatorMath.publish(computedSwing.price());
      BigDecimal publishedAtr = IndicatorMath.publish(computedSwing.atrAtSwing());
      return existingType != computedSwing.type()
          || existingPrice.compareTo(publishedPrice) != 0
          || existingAtr.compareTo(publishedAtr) != 0
          || !computedSwing.confirmationDate().equals(existingConfirmedDate);
    } else {
      return existingType != null;
    }
  }

  private List<PriceBar> loadBars(Ticker ticker, Timeframe timeframe) {
    if (timeframe == Timeframe.DAILY) {
      return dailyPriceRepository.findByTickerOrderByPriceDateAsc(ticker).stream()
          .map(PriceBar::from)
          .toList();
    } else if (timeframe == Timeframe.WEEKLY) {
      return weeklyPriceRepository.findByTickerOrderByPriceDateAsc(ticker).stream()
          .map(PriceBar::from)
          .toList();
    } else {
      log.error("Unsupported timeframe for loading market structure bars: {}", timeframe);
      throw new IllegalArgumentException("Unsupported timeframe: " + timeframe);
    }
  }
}
