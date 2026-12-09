package com.alphaflow.engine.calculators;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.calculators.cache.IndicatorDefinitions;
import com.alphaflow.engine.decisions.DailyCandleSnapshot;
import com.alphaflow.engine.decisions.OscillatorBands;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionContextBuilder;
import com.alphaflow.engine.decisions.TradeDecisionEvaluation;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeDecisionSeriesBundle;
import com.alphaflow.engine.pipeline.PipelineJob;
import com.alphaflow.persistence.entities.DailyCandlestickPattern;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.DailyPrice;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.TradeRuleDetail;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import com.alphaflow.persistence.repositories.DailyCandlestickPatternRepository;
import com.alphaflow.persistence.repositories.DailyIndicatorRepository;
import com.alphaflow.persistence.repositories.DailyMarketStructureRepository;
import com.alphaflow.persistence.repositories.DailyPriceRepository;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.WeeklyIndicatorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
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
 * Pipeline job evaluating Weekly MACD, Daily Stochastic, Daily RSI, Daily EMA crossover, Daily
 * Volume, and Daily Candlestick Patterns per ticker per day to persist incremental daily trade
 * decisions ({@code BUY} / {@code SELL} / {@code HOLD}).
 */
@Component
@Slf4j
public class TradeDecisionCalculator implements PipelineJob {

  public static final String JOB_NAME = "CALCULATE_TRADE_DECISION";
  public static final LocalDate MIN_HISTORY_DATE = LocalDate.of(1900, 1, 1);
  public static final LocalDate MAX_HISTORY_DATE = LocalDate.of(9999, 12, 31);
  public static final int DAILY_LOOKBACK_BUFFER_DAYS = 30;
  public static final int WEEKLY_LOOKBACK_BUFFER_WEEKS = 12;
  public static final int EXPECTED_EMA_DEFINITIONS = 3;

  private final DailyTradeDecisionRepository dailyTradeDecisionRepository;
  private final DailyIndicatorRepository dailyIndicatorRepository;
  private final WeeklyIndicatorRepository weeklyIndicatorRepository;
  private final DailyPriceRepository dailyPriceRepository;
  private final DailyCandlestickPatternRepository dailyCandlestickPatternRepository;
  private final DailyMarketStructureRepository dailyMarketStructureRepository;
  private final IndicatorDefinitions indicatorDefinitions;
  private final TradeDecisionEvaluator tradeDecisionEvaluator;

  @Autowired @Lazy private TradeDecisionCalculator self;

  public TradeDecisionCalculator(
      DailyTradeDecisionRepository dailyTradeDecisionRepository,
      DailyIndicatorRepository dailyIndicatorRepository,
      WeeklyIndicatorRepository weeklyIndicatorRepository,
      DailyPriceRepository dailyPriceRepository,
      DailyCandlestickPatternRepository dailyCandlestickPatternRepository,
      DailyMarketStructureRepository dailyMarketStructureRepository,
      IndicatorDefinitions indicatorDefinitions,
      TradeDecisionEvaluator tradeDecisionEvaluator) {
    this.dailyTradeDecisionRepository = dailyTradeDecisionRepository;
    this.dailyIndicatorRepository = dailyIndicatorRepository;
    this.weeklyIndicatorRepository = weeklyIndicatorRepository;
    this.dailyPriceRepository = dailyPriceRepository;
    this.dailyCandlestickPatternRepository = dailyCandlestickPatternRepository;
    this.dailyMarketStructureRepository = dailyMarketStructureRepository;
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
    List<Ticker> pendingTickers =
        dailyTradeDecisionRepository.findTickersWithPendingTradeDecisions();
    TradeDecisionCalculator proxy = (self != null) ? self : this;

    for (Ticker ticker : pendingTickers) {
      try {
        proxy.computeTradeDecisionsForTicker(ticker);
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
  public void computeTradeDecisionsForTicker(Ticker ticker) {
    IndicatorDefinition macdDef =
        indicatorDefinitions.getUniqueDefinition(IndicatorType.MACD, PriceSource.CLOSE);
    IndicatorDefinition stochasticDef =
        indicatorDefinitions.getUniqueDefinition(IndicatorType.STOCHASTIC, PriceSource.CLOSE);
    IndicatorDefinition rsiDef =
        indicatorDefinitions.getUniqueDefinition(IndicatorType.RSI, PriceSource.CLOSE);
    List<IndicatorDefinition> emaDefs =
        indicatorDefinitions.getDefinitionsSortedByPeriod(
            IndicatorType.EMA, PriceSource.CLOSE, EXPECTED_EMA_DEFINITIONS);
    IndicatorDefinition volumeSmaDef =
        indicatorDefinitions.getUniqueDefinition(IndicatorType.SMA, PriceSource.VOLUME);

    OscillatorBands oscillatorBands =
        TradeDecisionContextBuilder.resolveOscillatorBands(stochasticDef, rsiDef);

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
        loadSeriesBundle(
            ticker,
            macdDef.getIndicatorDefinitionId(),
            stochasticDef.getIndicatorDefinitionId(),
            rsiDef.getIndicatorDefinitionId(),
            emaDefs,
            volumeSmaDef.getIndicatorDefinitionId(),
            dailyFromDate,
            weeklyFromDate);

    List<DailyTradeDecision> decisionsToSave = new ArrayList<>();

    NavigableSet<LocalDate> candidateDates =
        (lastComputedDate != null)
            ? series.dailyStochasticByDate().navigableKeySet().tailSet(lastComputedDate, false)
            : series.dailyStochasticByDate().navigableKeySet();

    for (LocalDate evaluationDate : candidateDates) {
      TradeDecisionContext context =
          TradeDecisionContextBuilder.buildContext(evaluationDate, oscillatorBands, series);
      Optional<TradeDecisionEvaluation> evaluation = tradeDecisionEvaluator.evaluate(context);
      if (evaluation.isPresent()) {
        decisionsToSave.add(
            DailyTradeDecision.builder()
                .ticker(ticker)
                .priceDate(evaluationDate)
                .decision(evaluation.get().decision())
                .conviction(evaluation.get().conviction())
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
      Long macdDefId,
      Long stochasticDefId,
      Long rsiDefId,
      List<IndicatorDefinition> emaDefs,
      Long volumeSmaDefId,
      LocalDate dailyFromDate,
      LocalDate weeklyFromDate) {
    Long emaFastId = emaDefs.get(0).getIndicatorDefinitionId();
    Long emaMediumId = emaDefs.get(1).getIndicatorDefinitionId();
    Long emaSlowId = emaDefs.get(2).getIndicatorDefinitionId();

    List<Long> dailyDefinitionIds =
        List.of(stochasticDefId, rsiDefId, emaFastId, emaMediumId, emaSlowId, volumeSmaDefId);
    List<DailyIndicator> dailyIndicators =
        dailyIndicatorRepository.findSeriesBetween(
            ticker, dailyDefinitionIds, dailyFromDate, MAX_HISTORY_DATE);

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStochasticByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsiByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaFastByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaMediumByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaSlowByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyVolumeSmaByDate = new TreeMap<>();

    Map<Long, NavigableMap<LocalDate, Map<String, BigDecimal>>> dailyMapsByDefinition =
        Map.of(
            stochasticDefId, dailyStochasticByDate,
            rsiDefId, dailyRsiByDate,
            emaFastId, dailyEmaFastByDate,
            emaMediumId, dailyEmaMediumByDate,
            emaSlowId, dailyEmaSlowByDate,
            volumeSmaDefId, dailyVolumeSmaByDate);

    for (DailyIndicator indicator : dailyIndicators) {
      Long definitionId = indicator.getIndicatorDefinition().getIndicatorDefinitionId();
      Objects.requireNonNull(dailyMapsByDefinition.get(definitionId))
          .put(indicator.getPriceDate(), indicator.getValues());
    }

    List<WeeklyIndicator> weeklyMacdIndicators =
        weeklyIndicatorRepository.findSeriesBetween(
            ticker, List.of(macdDefId), weeklyFromDate, MAX_HISTORY_DATE);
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
          new DailyCandleSnapshot(
              price.getPriceOpen(),
              price.getPriceHigh(),
              price.getPriceLow(),
              price.getPriceClose(),
              price.getVolume()));
    }

    List<DailyCandlestickPattern> dailyPatterns =
        dailyCandlestickPatternRepository.findSeriesBetween(
            ticker, dailyFromDate, MAX_HISTORY_DATE);
    NavigableMap<LocalDate, List<CandlestickPattern>> dailyCandlestickPatternsByDate =
        new TreeMap<>();
    for (DailyCandlestickPattern patternRecord : dailyPatterns) {
      dailyCandlestickPatternsByDate
          .computeIfAbsent(patternRecord.getPriceDate(), ignored -> new ArrayList<>())
          .add(patternRecord.getPattern());
    }

    List<DailyMarketStructure> dailyStructures =
        dailyMarketStructureRepository.findSeriesBetween(ticker, dailyFromDate, MAX_HISTORY_DATE);
    NavigableMap<LocalDate, DowTrend> dailyTrendsByDate = new TreeMap<>();
    for (DailyMarketStructure structure : dailyStructures) {
      dailyTrendsByDate.put(structure.getPriceDate(), structure.getTrend());
    }

    return new TradeDecisionSeriesBundle(
        weeklyMacdByDate,
        dailyStochasticByDate,
        dailyRsiByDate,
        dailyEmaFastByDate,
        dailyEmaMediumByDate,
        dailyEmaSlowByDate,
        dailyVolumeSmaByDate,
        dailyCandlesByDate,
        dailyCandlestickPatternsByDate,
        dailyTrendsByDate);
  }

  private List<TradeRuleDetail> toRuleDetails(TradeDecisionEvaluation evaluation) {
    return evaluation.ruleResults().stream()
        .map(ruleResult ->
            new TradeRuleDetail(
                ruleResult.ruleName(),
                ruleResult.action(),
                ruleResult.condition(),
                ruleResult.values()))
        .toList();
  }
}
