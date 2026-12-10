package com.alphaflow.engine.decisions;

import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

/**
 * Bundled time-series maps (indexed by trading date) needed to assemble a {@link
 * TradeDecisionContext} for any target evaluation date.
 */
public record TradeDecisionSeriesBundle(
    NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacdByDate,
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStochasticByDate,
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsiByDate,
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaFastByDate,
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaMediumByDate,
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaSlowByDate,
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyVolumeSmaByDate,
    NavigableMap<LocalDate, DailyCandleSnapshot> dailyCandlesByDate,
    NavigableMap<LocalDate, List<CandlestickPattern>> dailyCandlestickPatternsByDate,
    NavigableMap<LocalDate, DowTrend> dailyTrendsByDate) {}
