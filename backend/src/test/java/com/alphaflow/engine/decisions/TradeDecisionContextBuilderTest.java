package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class TradeDecisionContextBuilderTest {

  @Test
  void testResolveIndicatorIdsSucceedsWhenAllPresent() {
    List<IndicatorDefinition> definitions =
        List.of(
            IndicatorDefinition.builder()
                .indicatorDefinitionId(1L)
                .indicatorType(IndicatorType.EMA)
                .source(PriceSource.CLOSE)
                .params(Map.of("period", 5))
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(2L)
                .indicatorType(IndicatorType.MACD)
                .source(PriceSource.VOLUME)
                .params(TradeDecisionContextBuilder.MACD_PARAMS)
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(3L)
                .indicatorType(IndicatorType.MACD)
                .source(PriceSource.CLOSE)
                .params(Map.of("fast", 5, "slow", 10, "signal", 4))
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(10L)
                .indicatorType(IndicatorType.MACD)
                .source(PriceSource.CLOSE)
                .params(TradeDecisionContextBuilder.MACD_PARAMS)
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(20L)
                .indicatorType(IndicatorType.STOCHASTIC)
                .source(PriceSource.CLOSE)
                .params(TradeDecisionContextBuilder.STOCHASTIC_PARAMS)
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(30L)
                .indicatorType(IndicatorType.RSI)
                .source(PriceSource.CLOSE)
                .params(TradeDecisionContextBuilder.RSI_PARAMS)
                .build());

    TradeDecisionIndicatorIds ids = TradeDecisionContextBuilder.resolveIndicatorIds(definitions);
    assertEquals(10L, ids.macdDefinitionId());
    assertEquals(20L, ids.stochasticDefinitionId());
    assertEquals(30L, ids.rsiDefinitionId());
  }

  @Test
  void testResolveIndicatorIdsThrowsWhenDefinitionMissing() {
    assertThrows(
        IllegalStateException.class,
        () -> TradeDecisionContextBuilder.resolveIndicatorIds(List.of()));
  }

  @Test
  void testBuildContextAlignsWeeklyMondayAndDailyTails() {
    NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacd = new TreeMap<>();
    weeklyMacd.put(LocalDate.of(2026, 11, 2), Map.of("macd", BigDecimal.ONE));
    weeklyMacd.put(LocalDate.of(2026, 11, 9), Map.of("macd", BigDecimal.TWO));
    weeklyMacd.put(LocalDate.of(2026, 11, 16), Map.of("macd", new BigDecimal("3")));
    weeklyMacd.put(LocalDate.of(2026, 11, 23), Map.of("macd", new BigDecimal("4")));
    weeklyMacd.put(LocalDate.of(2026, 11, 30), Map.of("macd", new BigDecimal("5")));

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStoch = new TreeMap<>();
    dailyStoch.put(LocalDate.of(2026, 11, 24), Map.of("k", new BigDecimal("30")));
    dailyStoch.put(LocalDate.of(2026, 11, 25), Map.of("k", new BigDecimal("40")));
    dailyStoch.put(LocalDate.of(2026, 11, 26), Map.of("k", new BigDecimal("50")));

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsi = new TreeMap<>();
    dailyRsi.put(LocalDate.of(2026, 11, 25), Map.of("value", new BigDecimal("52")));
    dailyRsi.put(LocalDate.of(2026, 11, 26), Map.of("value", new BigDecimal("55")));

    // Thursday Nov 26 aligns to Monday Nov 23 (takes Nov 9, Nov 16, Nov 23)
    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            LocalDate.of(2026, 11, 26), weeklyMacd, dailyStoch, dailyRsi);

    assertEquals(3, context.weeklyMacdBars().size());
    assertEquals(BigDecimal.TWO, context.weeklyMacdBars().getFirst().get("macd"));
    assertEquals(new BigDecimal("4"), context.weeklyMacdBars().getLast().get("macd"));

    assertEquals(2, context.dailyStochasticBars().size());
    assertEquals(new BigDecimal("40"), context.dailyStochasticBars().getFirst().get("k"));
    assertEquals(new BigDecimal("50"), context.dailyStochasticBars().getLast().get("k"));

    assertEquals(2, context.dailyRsiBars().size());
    assertEquals(new BigDecimal("55"), context.dailyRsiBars().getLast().get("value"));
  }

  @Test
  void testBuildContextReturnsEmptyDailyListsWhenDateMissing() {
    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            LocalDate.of(2026, 11, 26), new TreeMap<>(), new TreeMap<>(), new TreeMap<>());

    assertTrue(context.weeklyMacdBars().isEmpty());
    assertTrue(context.dailyStochasticBars().isEmpty());
    assertTrue(context.dailyRsiBars().isEmpty());
  }
}
