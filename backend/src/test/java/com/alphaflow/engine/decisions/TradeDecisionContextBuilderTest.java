package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import com.alphaflow.persistence.enums.PriceSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class TradeDecisionContextBuilderTest {

  private static final Map<String, Integer> MACD_PARAMS =
      Map.of(
          IndicatorParamKey.FAST.getValue(),
          12,
          IndicatorParamKey.SLOW.getValue(),
          26,
          IndicatorParamKey.SIGNAL.getValue(),
          9);
  private static final Map<String, Integer> FULL_STOCH_PARAMS =
      Map.of(
          IndicatorParamKey.K.getValue(),
          14,
          IndicatorParamKey.K_SMOOTH.getValue(),
          3,
          IndicatorParamKey.D_SMOOTH.getValue(),
          3,
          IndicatorParamKey.UPPER_BAND.getValue(),
          80,
          IndicatorParamKey.LOWER_BAND.getValue(),
          20);
  private static final Map<String, Integer> FULL_RSI_PARAMS =
      Map.of(
          IndicatorParamKey.PERIOD.getValue(),
          14,
          IndicatorParamKey.UPPER_BAND.getValue(),
          70,
          IndicatorParamKey.LOWER_BAND.getValue(),
          30);

  @Test
  void testResolveIndicatorIdsSucceedsWhenUniqueDefinitionsPresent() {
    List<IndicatorDefinition> definitions =
        List.of(
            IndicatorDefinition.builder()
                .indicatorDefinitionId(1L)
                .indicatorType(IndicatorType.EMA)
                .source(PriceSource.CLOSE)
                .params(Map.of(IndicatorParamKey.PERIOD.getValue(), 5))
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(2L)
                .indicatorType(IndicatorType.MACD)
                .source(PriceSource.VOLUME)
                .params(MACD_PARAMS)
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(10L)
                .indicatorType(IndicatorType.MACD)
                .source(PriceSource.CLOSE)
                .params(MACD_PARAMS)
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(20L)
                .indicatorType(IndicatorType.STOCHASTIC)
                .source(PriceSource.CLOSE)
                .params(FULL_STOCH_PARAMS)
                .build(),
            IndicatorDefinition.builder()
                .indicatorDefinitionId(30L)
                .indicatorType(IndicatorType.RSI)
                .source(PriceSource.CLOSE)
                .params(FULL_RSI_PARAMS)
                .build());

    TradeDecisionIndicatorIds ids = TradeDecisionContextBuilder.resolveIndicatorIds(definitions);
    assertEquals(10L, ids.macdDefinitionId());
    assertEquals(20L, ids.stochasticDefinitionId());
    assertEquals(30L, ids.rsiDefinitionId());
    assertEquals(new BigDecimal("80"), ids.stochasticUpperBand());
    assertEquals(new BigDecimal("20"), ids.stochasticLowerBand());
    assertEquals(new BigDecimal("70"), ids.rsiUpperBand());
    assertEquals(new BigDecimal("30"), ids.rsiLowerBand());
  }

  @Test
  void testResolveIndicatorIdsThrowsWhenMissingAmbiguousOrInvalidBands() {
    assertThrows(
        IllegalStateException.class,
        () -> TradeDecisionContextBuilder.resolveIndicatorIds(List.of()));

    IndicatorDefinition macdDef =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(10L)
            .indicatorType(IndicatorType.MACD)
            .source(PriceSource.CLOSE)
            .params(MACD_PARAMS)
            .build();
    IndicatorDefinition duplicateMacd =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(11L)
            .indicatorType(IndicatorType.MACD)
            .source(PriceSource.CLOSE)
            .params(MACD_PARAMS)
            .build();
    IndicatorDefinition stochValid =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(20L)
            .indicatorType(IndicatorType.STOCHASTIC)
            .source(PriceSource.CLOSE)
            .params(FULL_STOCH_PARAMS)
            .build();
    IndicatorDefinition rsiValid =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(30L)
            .indicatorType(IndicatorType.RSI)
            .source(PriceSource.CLOSE)
            .params(FULL_RSI_PARAMS)
            .build();

    assertThrows(
        IllegalStateException.class,
        () ->
            TradeDecisionContextBuilder.resolveIndicatorIds(
                List.of(macdDef, duplicateMacd, stochValid, rsiValid)));

    IndicatorDefinition stochWithoutBands =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(20L)
            .indicatorType(IndicatorType.STOCHASTIC)
            .source(PriceSource.CLOSE)
            .params(Map.of(IndicatorParamKey.K.getValue(), 14))
            .build();

    assertThrows(
        IllegalStateException.class,
        () ->
            TradeDecisionContextBuilder.resolveIndicatorIds(
                List.of(macdDef, stochWithoutBands, rsiValid)));

    IndicatorDefinition stochInvertedBands =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(20L)
            .indicatorType(IndicatorType.STOCHASTIC)
            .source(PriceSource.CLOSE)
            .params(
                Map.of(
                    IndicatorParamKey.UPPER_BAND.getValue(),
                    20,
                    IndicatorParamKey.LOWER_BAND.getValue(),
                    80))
            .build();

    assertThrows(
        IllegalStateException.class,
        () ->
            TradeDecisionContextBuilder.resolveIndicatorIds(
                List.of(macdDef, stochInvertedBands, rsiValid)));
  }

  @Test
  void testBuildContextAlignsWeeklyMondayAndDailyTails() {
    String macdKey = IndicatorValueKey.MACD.getValue();
    NavigableMap<LocalDate, Map<String, BigDecimal>> weeklyMacd = new TreeMap<>();
    weeklyMacd.put(LocalDate.of(2026, 11, 2), Map.of(macdKey, BigDecimal.ONE));
    weeklyMacd.put(LocalDate.of(2026, 11, 9), Map.of(macdKey, BigDecimal.TWO));
    weeklyMacd.put(LocalDate.of(2026, 11, 16), Map.of(macdKey, new BigDecimal("3")));
    weeklyMacd.put(LocalDate.of(2026, 11, 23), Map.of(macdKey, new BigDecimal("4")));
    weeklyMacd.put(LocalDate.of(2026, 11, 30), Map.of(macdKey, new BigDecimal("5")));

    String fastKey = IndicatorValueKey.K.getValue();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyStoch = new TreeMap<>();
    dailyStoch.put(LocalDate.of(2026, 11, 24), Map.of(fastKey, new BigDecimal("30")));
    dailyStoch.put(LocalDate.of(2026, 11, 25), Map.of(fastKey, new BigDecimal("40")));
    dailyStoch.put(LocalDate.of(2026, 11, 26), Map.of(fastKey, new BigDecimal("50")));

    String valueKey = IndicatorValueKey.VALUE.getValue();
    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyRsi = new TreeMap<>();
    dailyRsi.put(LocalDate.of(2026, 11, 25), Map.of(valueKey, new BigDecimal("52")));
    dailyRsi.put(LocalDate.of(2026, 11, 26), Map.of(valueKey, new BigDecimal("55")));

    TradeDecisionIndicatorIds config =
        new TradeDecisionIndicatorIds(
            10L,
            20L,
            30L,
            new BigDecimal("80"),
            new BigDecimal("20"),
            new BigDecimal("70"),
            new BigDecimal("30"));

    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            LocalDate.of(2026, 11, 26), config, weeklyMacd, dailyStoch, dailyRsi);

    assertEquals(2, context.weeklyMacdBars().size());
    assertEquals(new BigDecimal("3"), context.weeklyMacdBars().getFirst().get(macdKey));
    assertEquals(new BigDecimal("4"), context.weeklyMacdBars().getLast().get(macdKey));

    assertEquals(2, context.dailyStochasticBars().size());
    assertEquals(new BigDecimal("40"), context.dailyStochasticBars().getFirst().get(fastKey));
    assertEquals(new BigDecimal("50"), context.dailyStochasticBars().getLast().get(fastKey));

    assertEquals(2, context.dailyRsiBars().size());
    assertEquals(new BigDecimal("55"), context.dailyRsiBars().getLast().get(valueKey));
    assertEquals(new BigDecimal("80"), context.stochasticUpperBand());
    assertEquals(new BigDecimal("30"), context.rsiLowerBand());
  }

  @Test
  void testBuildContextReturnsEmptyDailyListsWhenDateMissing() {
    TradeDecisionIndicatorIds config =
        new TradeDecisionIndicatorIds(
            10L,
            20L,
            30L,
            new BigDecimal("80"),
            new BigDecimal("20"),
            new BigDecimal("70"),
            new BigDecimal("30"));

    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            LocalDate.of(2026, 11, 26),
            config,
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>());

    assertTrue(context.weeklyMacdBars().isEmpty());
    assertTrue(context.dailyStochasticBars().isEmpty());
    assertTrue(context.dailyRsiBars().isEmpty());
  }
}
