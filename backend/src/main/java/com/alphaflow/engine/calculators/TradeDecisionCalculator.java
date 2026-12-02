package com.alphaflow.engine.calculators;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.calculators.cache.IndicatorDefinitions;
import com.alphaflow.engine.decisions.DailyCandleSnapshot;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionContextBuilder;
import com.alphaflow.engine.decisions.TradeDecisionEvaluation;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeDecisionIndicatorIds;
import com.alphaflow.engine.decisions.TradeDecisionSeriesBundle;
import com.alphaflow.engine.pipeline.PipelineJob;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.DailyPrice;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.TradeRuleDetail;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.repositories.DailyIndicatorRepository;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.WeeklyIndicatorRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pipeline job evaluating Weekly MACD, Daily Stochastic, Daily RSI, Daily EMA alignment, and Daily
 * Volume per ticker per day to persist incremental daily trade decisions ({@code BUY} / {@code
 * SELL} / {@code HOLD}).
 */
@Component
@Slf4j
public class TradeDecisionCalculator implements PipelineJob {

  public static final String JOB_NAME = "CALCULATE_TRADE_DECISION";
  public static final LocalDate MIN_HISTORY_DATE = LocalDate.of(1900, 1, 1);
  public static final LocalDate MAX_HISTORY_DATE = LocalDate.of(9999, 12, 31);
  public static final int DAILY_LOOKBACK_BUFFER_DAYS = 30;
  public static final int WEEKLY_LOOKBACK_BUFFER_WEEKS = 12;

  private final DailyTradeDecisionRepository dailyTradeDecisionRepository;
  private final DailyIndicatorRepository dailyIndicatorRepository;
  private final WeeklyIndicatorRepository weeklyIndicatorRepository;
  private final DailyPriceRepository dailyPriceRepository;
  private final IndicatorDefinitions indicatorDefinitions;
  private final TradeDecisionEvaluator tradeDecisionEvaluator;

  @Autowired @Lazy private TradeDecisionCalculator self;

  public TradeDecisionCalculator(
      DailyTradeDecisionRepository dailyTradeDecisionRepository,
      DailyIndicatorRepository dailyIndicatorRepository,
      WeeklyIndicatorRepository weeklyIndicatorRepository,
      DailyPriceRepository dailyPriceRepository,
      IndicatorDefinitions indicatorDefinitions,
      TradeDecisionEvaluator tradeDecisionEvaluator) {
    this.dailyTradeDecisionRepository = dailyTradeDecisionRepository;
    this.dailyIndicatorRepository = dailyIndicatorRepository;
    this.weeklyIndicatorRepository = weeklyIndicatorRepository;
    this.dailyPriceRepository = dailyPriceRepository;
    this.indicatorDefinitions = indicatorDefinitions;
    this.tradeDecisionEvaluator = tradeDecisionEvaluator;
  }

  @Override
  public String getJobName() {
    return JOB_NAME;
  }

  @Override
  public boolean shouldRun(Timeframe timeframe) {
    return dailyTradeDecisionRepository.hasPendingTradeDecisions();
  }

  @Override
  public void execute(Timeframe timeframe) {
    TradeDecisionIndicatorIds indicatorIds =
        TradeDecisionContextBuilder.resolveIndicatorIds(indicatorDefinitions.getDefinitions());
    List<Ticker> pendingTickers =
        dailyTradeDecisionRepository.findTickersWithPendingTradeDecisions();
    TradeDecisionCalculator proxy = (self != null) ? self : this;
    LocalDate today = LocalDate.now(ZoneOffset.UTC);

    for (Ticker ticker : pendingTickers) {
      try {
        proxy.computeTradeDecisionsForTicker(ticker, indicatorIds, today);
      } catch (RuntimeException exception) {
        log.error(
            "Failed to compute trade decisions for ticker {}: {}",
            ticker.getTickerSymbol(),
            exception.getMessage(),
            exception);
      }
    }
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void computeTradeDecisionsForTicker(
      Ticker ticker, TradeDecisionIndicatorIds indicatorIds, LocalDate today) {
    DailyTradeDecision latestDecision =
        dailyTradeDecisionRepository.findTopByTickerOrderByPriceDateDesc(ticker).orElse(null);
    LocalDate lastComputedDate = (latestDecision != null) ? latestDecision.getPriceDate() : null;

    LocalDate dailyFromDate =
        (lastComputedDate != null)
            ? lastComputedDate.minusDays(DAILY_LOOKBACK_BUFFER_DAYS)
            : MIN_HISTORY_DATE;
    LocalDate weeklyFromDate =
        (lastComputedDate != null)
            ? lastComputedDate.minusWeeks(WEEKLY_LOOKBACK_BUFFER_WEEKS)
            : MIN_HISTORY_DATE;

    TradeDecisionSeriesBundle series =
        loadSeriesBundle(ticker, indicatorIds, dailyFromDate, weeklyFromDate);

    List<DailyTradeDecision> decisionsToSave = new ArrayList<>();

    if (latestDecision != null) {
      LocalDate latestWeekMonday =
          lastComputedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      if (PipelineGating.isInProgressTradingWeek(latestWeekMonday, today)) {
        refreshInProgressDecision(latestDecision, indicatorIds, series, decisionsToSave);
      }
    }

    NavigableSet<LocalDate> candidateDates =
        (lastComputedDate != null)
            ? series.dailyStochasticByDate().navigableKeySet().tailSet(lastComputedDate, false)
            : series.dailyStochasticByDate().navigableKeySet();

    for (LocalDate evaluationDate : candidateDates) {
      TradeDecisionContext context =
          TradeDecisionContextBuilder.buildContext(evaluationDate, indicatorIds, series);
      Optional<TradeDecisionEvaluation> evaluation = tradeDecisionEvaluator.evaluate(context);
      if (evaluation.isPresent()) {
        decisionsToSave.add(
            DailyTradeDecision.builder()
                .ticker(ticker)
                .priceDate(evaluationDate)
                .decision(evaluation.get().decision())
                .ruleDetails(toRuleDetails(evaluation.get()))
                .build());
      } else {
        log.debug(
            "Ticker {}: Skipping trade decision on {} due to insufficient indicator history.",
            ticker.getTickerSymbol(),
            evaluationDate);
      }
    }

    if (!decisionsToSave.isEmpty()) {
      dailyTradeDecisionRepository.saveAll(decisionsToSave);
      log.info(
          "Ticker {}: Saved {} daily trade decisions.",
          ticker.getTickerSymbol(),
          decisionsToSave.size());
    } else {
      log.debug(
          "Ticker {}: No eligible daily trade decisions to persist.", ticker.getTickerSymbol());
    }
  }

  private TradeDecisionSeriesBundle loadSeriesBundle(
      Ticker ticker,
      TradeDecisionIndicatorIds indicatorIds,
      LocalDate dailyFromDate,
      LocalDate weeklyFromDate) {
    List<DailyIndicator> dailyIndicators =
        dailyIndicatorRepository.findSeriesBetween(
            ticker, indicatorIds.dailyDefinitionIds(), dailyFromDate, MAX_HISTORY_DATE);

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStochasticByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsiByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaFastByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaMediumByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaSlowByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyVolumeSmaByDate = new TreeMap<>();

    Map<Long, NavigableMap<LocalDate, Map<String, BigDecimal>>> dailyMapsByDefinition =
        Map.of(
            indicatorIds.stochasticDefinitionId(), dailyStochasticByDate,
            indicatorIds.rsiDefinitionId(), dailyRsiByDate,
            indicatorIds.emaFastDefinitionId(), dailyEmaFastByDate,
            indicatorIds.emaMediumDefinitionId(), dailyEmaMediumByDate,
            indicatorIds.emaSlowDefinitionId(), dailyEmaSlowByDate,
            indicatorIds.volumeSmaDefinitionId(), dailyVolumeSmaByDate);

    for (DailyIndicator indicator : dailyIndicators) {
      Long definitionId = indicator.getIndicatorDefinition().getIndicatorDefinitionId();
      Objects.requireNonNull(dailyMapsByDefinition.get(definitionId))
          .put(indicator.getPriceDate(), indicator.getValues());
    }

    List<WeeklyIndicator> weeklyMacdIndicators =
        weeklyIndicatorRepository.findSeriesBetween(
            ticker, List.of(indicatorIds.macdDefinitionId()), weeklyFromDate, MAX_HISTORY_DATE);
    NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacdByDate = new TreeMap<>();
    for (WeeklyIndicator indicator : weeklyMacdIndicators) {
      weeklyMacdByDate.put(indicator.getPriceDate(), indicator.getValues());
    }

    List<DailyPrice> dailyPrices =
        dailyPriceRepository.findByTickerAndPriceDateGreaterThanEqualOrderByPriceDateAsc(
            ticker, dailyFromDate);
    NavigableMap<LocalDate, DailyCandleSnapshot> dailyCandlesByDate = new TreeMap<>();
    for (DailyPrice price : dailyPrices) {
      dailyCandlesByDate.put(
          price.getPriceDate(),
          new DailyCandleSnapshot(price.getPriceOpen(), price.getPriceClose(), price.getVolume()));
    }

    return new TradeDecisionSeriesBundle(
        weeklyMacdByDate,
        dailyStochasticByDate,
        dailyRsiByDate,
        dailyEmaFastByDate,
        dailyEmaMediumByDate,
        dailyEmaSlowByDate,
        dailyVolumeSmaByDate,
        dailyCandlesByDate);
  }

  private void refreshInProgressDecision(
      DailyTradeDecision latestDecision,
      TradeDecisionIndicatorIds indicatorIds,
      TradeDecisionSeriesBundle series,
      List<DailyTradeDecision> decisionsToSave) {
    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            latestDecision.getPriceDate(), indicatorIds, series);
    Optional<TradeDecisionEvaluation> evaluation = tradeDecisionEvaluator.evaluate(context);
    if (evaluation.isPresent()) {
      List<TradeRuleDetail> updatedDetails = toRuleDetails(evaluation.get());
      if (latestDecision.getDecision() != evaluation.get().decision()
          || hasRuleDetailsChanged(latestDecision.getRuleDetails(), updatedDetails)) {
        latestDecision.setDecision(evaluation.get().decision());
        latestDecision.setRuleDetails(updatedDetails);
        decisionsToSave.add(latestDecision);
      }
    }
  }

  private List<TradeRuleDetail> toRuleDetails(TradeDecisionEvaluation evaluation) {
    return evaluation.ruleResults().stream()
        .map(
            ruleResult ->
                new TradeRuleDetail(
                    ruleResult.ruleName(),
                    ruleResult.action(),
                    ruleResult.condition(),
                    ruleResult.values()))
        .toList();
  }

  private boolean hasRuleDetailsChanged(
      List<TradeRuleDetail> existing, List<TradeRuleDetail> updated) {
    if (existing.size() != updated.size()) {
      return true;
    }
    for (int i = 0; i < existing.size(); i++) {
      TradeRuleDetail oldDetail = existing.get(i);
      TradeRuleDetail newDetail = updated.get(i);
      if (!oldDetail.ruleName().equals(newDetail.ruleName())
          || oldDetail.action() != newDetail.action()
          || !Objects.equals(oldDetail.condition(), newDetail.condition())
          || hasValuesChanged(oldDetail.values(), newDetail.values())) {
        return true;
      }
    }
    return false;
  }

  private boolean hasValuesChanged(
      Map<String, BigDecimal> existing, Map<String, BigDecimal> updated) {
    if (existing.size() != updated.size()) {
      return true;
    }
    for (Map.Entry<String, BigDecimal> entry : updated.entrySet()) {
      BigDecimal existingVal = existing.get(entry.getKey());
      if (existingVal == null || existingVal.compareTo(entry.getValue()) != 0) {
        return true;
      }
    }
    return false;
  }
}
