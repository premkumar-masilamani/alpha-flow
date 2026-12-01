package com.alphaflow.api.services;

import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.dtos.TradeRuleVerdictDto;
import com.alphaflow.engine.calculators.TradeDecisionCalculator;
import com.alphaflow.engine.calculators.cache.IndicatorDefinitions;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeDecisionContextBuilder;
import com.alphaflow.engine.decisions.TradeDecisionEvaluator;
import com.alphaflow.engine.decisions.TradeDecisionIndicatorIds;
import com.alphaflow.persistence.entities.DailyIndicator;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyIndicator;
import com.alphaflow.persistence.repositories.DailyIndicatorRepository;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import com.alphaflow.persistence.repositories.WeeklyIndicatorRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@Slf4j
public class TradeDecisionService {

  private final DailyTradeDecisionRepository dailyTradeDecisionRepository;
  private final DailyIndicatorRepository dailyIndicatorRepository;
  private final WeeklyIndicatorRepository weeklyIndicatorRepository;
  private final IndicatorDefinitions indicatorDefinitions;
  private final TradeDecisionEvaluator tradeDecisionEvaluator;

  public TradeDecisionService(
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

  public List<TradeDecisionDto> getTradeDecisions(
      Ticker ticker, int page, int size, boolean includeRules) {
    log.debug(
        "Fetching daily trade decisions for ticker {} (page={}, size={}, includeRules={})",
        ticker.getTickerSymbol(),
        page,
        size,
        includeRules);
    return dailyTradeDecisionRepository
        .findByTickerOrderByPriceDateDesc(ticker, PageRequest.of(page, size))
        .getContent()
        .stream()
        .map(
            decision -> {
              List<TradeRuleVerdictDto> rules =
                  includeRules
                      ? evaluateRuleBreakdown(ticker, decision.getPriceDate())
                      : List.of();
              return new TradeDecisionDto(decision.getPriceDate(), decision.getDecision(), rules);
            })
        .toList();
  }

  private List<TradeRuleVerdictDto> evaluateRuleBreakdown(Ticker ticker, LocalDate decisionDate) {
    TradeDecisionIndicatorIds indicatorIds =
        TradeDecisionContextBuilder.resolveIndicatorIds(indicatorDefinitions.getDefinitions());

    LocalDate dailyFrom =
        decisionDate.minusDays(TradeDecisionCalculator.DAILY_LOOKBACK_BUFFER_DAYS);
    LocalDate weeklyFrom =
        decisionDate.minusWeeks(TradeDecisionCalculator.WEEKLY_LOOKBACK_BUFFER_WEEKS);

    List<DailyIndicator> dailyIndicators =
        dailyIndicatorRepository.findSeriesBetween(
            ticker,
            List.of(indicatorIds.stochasticDefinitionId(), indicatorIds.rsiDefinitionId()),
            dailyFrom,
            decisionDate);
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
            ticker, List.of(indicatorIds.macdDefinitionId()), weeklyFrom, decisionDate);
    NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacdByDate = new TreeMap<>();
    for (WeeklyIndicator indicator : weeklyMacdIndicators) {
      weeklyMacdByDate.put(indicator.getPriceDate(), indicator.getValues());
    }

    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            decisionDate, weeklyMacdByDate, dailyStochasticByDate, dailyRsiByDate);

    return tradeDecisionEvaluator
        .evaluate(context)
        .map(
            evaluation ->
                evaluation.ruleResults().stream()
                    .map(
                        ruleResult ->
                            new TradeRuleVerdictDto(
                                ruleResult.ruleName(),
                                ruleResult.action(),
                                ruleResult.condition(),
                                ruleResult.values()))
                    .toList())
        .orElse(List.of());
  }
}
