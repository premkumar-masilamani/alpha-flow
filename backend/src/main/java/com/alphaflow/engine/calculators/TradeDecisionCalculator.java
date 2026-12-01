package com.alphaflow.engine.calculators;

import com.alphaflow.common.enums.Timeframe;
import com.alphaflow.engine.calculators.cache.IndicatorDefinitions;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionContextBuilder;
import com.alphaflow.engine.decisions.TradeDecisionEvaluation;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeDecisionIndicatorIds;
import com.alphaflow.engine.pipeline.PipelineJob;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.TradeRuleDetail;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.repositories.DailyIndicatorRepository;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.WeeklyIndicatorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pipeline job evaluating Weekly MACD, Daily Stochastic, and Daily RSI per ticker per day to
 * persist incremental daily trade decisions ({@code BUY} / {@code SELL} / {@code HOLD}).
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
  private final IndicatorDefinitions indicatorDefinitions;
  private final TradeDecisionEvaluator tradeDecisionEvaluator;

  @Autowired @Lazy private TradeDecisionCalculator self;

  public TradeDecisionCalculator(
      DailyTradeDecisionRepository dailyTradeDecisionRepository,
      DailyIndicatorRepository dailyIndicatorRepository,
      WeeklyIndicatorRepository weeklyIndicatorRepository,
      IndicatorDefinitions indicatorDefinitions,
      TradeDecisionEvaluator tradeDecisionEvaluator) {
    this.dailyTradeDecisionRepository = dailyTradeDecisionRepository;
    this.dailyIndicatorRepository = dailyIndicatorRepository;
    this.weeklyIndicatorRepository = weeklyIndicatorRepository;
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

    for (Ticker ticker : pendingTickers) {
      try {
        proxy.computeTradeDecisionsForTicker(ticker, indicatorIds);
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
      Ticker ticker, TradeDecisionIndicatorIds indicatorIds) {
    LocalDate lastComputedDate =
        dailyTradeDecisionRepository.findLatestPriceDateByTicker(ticker).orElse(null);

    LocalDate dailyFromDate =
        (lastComputedDate != null)
            ? lastComputedDate.minusDays(DAILY_LOOKBACK_BUFFER_DAYS)
            : MIN_HISTORY_DATE;
    LocalDate weeklyFromDate =
        (lastComputedDate != null)
            ? lastComputedDate.minusWeeks(WEEKLY_LOOKBACK_BUFFER_WEEKS)
            : MIN_HISTORY_DATE;

    List<DailyIndicator> dailyIndicators =
        dailyIndicatorRepository.findSeriesBetween(
            ticker,
            List.of(indicatorIds.stochasticDefinitionId(), indicatorIds.rsiDefinitionId()),
            dailyFromDate,
            MAX_HISTORY_DATE);

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStochasticByDate = new TreeMap<>();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsiByDate = new TreeMap<>();
    for (DailyIndicator indicator : dailyIndicators) {
      Long definitionId = indicator.getIndicatorDefinition().getIndicatorDefinitionId();
      if (definitionId.equals(indicatorIds.stochasticDefinitionId())) {
        dailyStochasticByDate.put(indicator.getPriceDate(), indicator.getValues());
      } else {
        dailyRsiByDate.put(indicator.getPriceDate(), indicator.getValues());
      }
    }

    List<WeeklyIndicator> weeklyMacdIndicators =
        weeklyIndicatorRepository.findSeriesBetween(
            ticker, List.of(indicatorIds.macdDefinitionId()), weeklyFromDate, MAX_HISTORY_DATE);
    NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacdByDate = new TreeMap<>();
    for (WeeklyIndicator indicator : weeklyMacdIndicators) {
      weeklyMacdByDate.put(indicator.getPriceDate(), indicator.getValues());
    }

    NavigableSet<LocalDate> candidateDates =
        (lastComputedDate != null)
            ? dailyStochasticByDate.navigableKeySet().tailSet(lastComputedDate, false)
            : dailyStochasticByDate.navigableKeySet();

    List<DailyTradeDecision> decisionsToSave = new ArrayList<>();
    for (LocalDate evaluationDate : candidateDates) {
      TradeDecisionContext context =
          TradeDecisionContextBuilder.buildContext(
              evaluationDate, indicatorIds, weeklyMacdByDate, dailyStochasticByDate, dailyRsiByDate);
      Optional<TradeDecisionEvaluation> evaluation = tradeDecisionEvaluator.evaluate(context);
      if (evaluation.isPresent()) {
        List<TradeRuleDetail> ruleDetails =
            evaluation.get().ruleResults().stream()
                .map(
                    ruleResult ->
                        new TradeRuleDetail(
                            ruleResult.ruleName(),
                            ruleResult.action(),
                            ruleResult.condition(),
                            ruleResult.values()))
                .toList();
        decisionsToSave.add(
            DailyTradeDecision.builder()
                .ticker(ticker)
                .priceDate(evaluationDate)
                .decision(evaluation.get().decision())
                .ruleDetails(ruleDetails)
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
}
