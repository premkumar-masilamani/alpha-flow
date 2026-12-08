package com.alphaflow.api.services;

import com.alphaflow.api.dtos.TradeDecisionDto;
import com.alphaflow.api.dtos.TradeRuleVerdictDto;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.repositories.DailyTradeDecisionRepository;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@Slf4j
public class TradeDecisionService {

  private final DailyTradeDecisionRepository dailyTradeDecisionRepository;

  public TradeDecisionService(DailyTradeDecisionRepository dailyTradeDecisionRepository) {
    this.dailyTradeDecisionRepository = dailyTradeDecisionRepository;
  }

  public List<TradeDecisionDto> getTradeDecisions(Ticker ticker, int page, int size) {
    log.debug(
        "Fetching daily trade decisions for ticker {} (page={}, size={})",
        ticker.getTickerSymbol(),
        page,
        size);
    return dailyTradeDecisionRepository
        .findByTickerOrderByPriceDateDesc(ticker, PageRequest.of(page, size))
        .getContent()
        .stream()
        .map(this::toDto)
        .toList();
  }

  private TradeDecisionDto toDto(DailyTradeDecision decision) {
    List<TradeRuleVerdictDto> rules =
        decision.getRuleDetails().stream()
            .map(
                detail ->
                    new TradeRuleVerdictDto(
                        detail.ruleName(), detail.action(), detail.condition(), detail.values()))
            .toList();
    return new TradeDecisionDto(
        decision.getPriceDate(), decision.getDecision(), decision.getConviction(), rules);
  }
}
