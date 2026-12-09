package com.alphaflow.engine.decisions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.CandlestickPattern;
import com.alphaflow.persistence.enums.DowTrend;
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
  private static final OscillatorBands DEFAULT_BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));

  @Test
  void testResolveOscillatorBandsSucceedsAndValidatesErrors() {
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

    OscillatorBands bands =
        TradeDecisionContextBuilder.resolveOscillatorBands(stochValid, rsiValid);
    assertEquals(new BigDecimal("80"), bands.stochasticUpperBand());
    assertEquals(new BigDecimal("20"), bands.stochasticLowerBand());
    assertEquals(new BigDecimal("70"), bands.rsiUpperBand());
    assertEquals(new BigDecimal("30"), bands.rsiLowerBand());

    IndicatorDefinition stochWithoutBands =
        IndicatorDefinition.builder()
            .indicatorDefinitionId(20L)
            .indicatorType(IndicatorType.STOCHASTIC)
            .source(PriceSource.CLOSE)
            .params(Map.of(IndicatorParamKey.K.getValue(), 14))
            .build();
    assertThrows(
        IllegalStateException.class,
        () -> TradeDecisionContextBuilder.resolveOscillatorBands(stochWithoutBands, rsiValid));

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
        () -> TradeDecisionContextBuilder.resolveOscillatorBands(stochInvertedBands, rsiValid));
  }

  @Test
  void testBuildContextAlignsWeeklyMondayAndAllDailyTails() {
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

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaFast = new TreeMap<>();
    dailyEmaFast.put(LocalDate.of(2026, 11, 25), Map.of(valueKey, new BigDecimal("108")));
    dailyEmaFast.put(LocalDate.of(2026, 11, 26), Map.of(valueKey, new BigDecimal("110")));

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaMedium = new TreeMap<>();
    dailyEmaMedium.put(LocalDate.of(2026, 11, 25), Map.of(valueKey, new BigDecimal("104")));
    dailyEmaMedium.put(LocalDate.of(2026, 11, 26), Map.of(valueKey, new BigDecimal("105")));

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyEmaSlow = new TreeMap<>();
    dailyEmaSlow.put(LocalDate.of(2026, 11, 25), Map.of(valueKey, new BigDecimal("99")));
    dailyEmaSlow.put(LocalDate.of(2026, 11, 26), Map.of(valueKey, new BigDecimal("100")));

    NavigableMap<LocalDate, Map<String, BigDecimal>> dailyVolSma = new TreeMap<>();
    dailyVolSma.put(LocalDate.of(2026, 11, 25), Map.of(valueKey, new BigDecimal("1500000")));
    dailyVolSma.put(LocalDate.of(2026, 11, 26), Map.of(valueKey, new BigDecimal("1600000")));

    NavigableMap<LocalDate, DailyCandleSnapshot> dailyCandles = new TreeMap<>();
    dailyCandles.put(
        LocalDate.of(2026, 11, 26),
        new DailyCandleSnapshot(
            new BigDecimal("102"),
            new BigDecimal("107"),
            new BigDecimal("101"),
            new BigDecimal("106"),
            new BigDecimal("2100000")));

    NavigableMap<LocalDate, List<CandlestickPattern>> dailyPatterns = new TreeMap<>();
    dailyPatterns.put(LocalDate.of(2026, 11, 26), List.of(CandlestickPattern.HAMMER));

    NavigableMap<LocalDate, DowTrend> dailyTrends = new TreeMap<>();
    dailyTrends.put(LocalDate.of(2026, 11, 26), DowTrend.DOWNTREND);

    TradeDecisionSeriesBundle series =
        new TradeDecisionSeriesBundle(
            weeklyMacd,
            dailyStoch,
            dailyRsi,
            dailyEmaFast,
            dailyEmaMedium,
            dailyEmaSlow,
            dailyVolSma,
            dailyCandles,
            dailyPatterns,
            dailyTrends);

    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(LocalDate.of(2026, 11, 26), DEFAULT_BANDS, series);

    assertEquals(2, context.weeklyMacdBars().size());
    assertEquals(new BigDecimal("3"), context.weeklyMacdBars().getFirst().get(macdKey));
    assertEquals(new BigDecimal("4"), context.weeklyMacdBars().getLast().get(macdKey));

    assertEquals(2, context.dailyStochasticBars().size());
    assertEquals(new BigDecimal("40"), context.dailyStochasticBars().getFirst().get(fastKey));
    assertEquals(new BigDecimal("50"), context.dailyStochasticBars().getLast().get(fastKey));

    assertEquals(2, context.dailyRsiBars().size());
    assertEquals(new BigDecimal("55"), context.dailyRsiBars().getLast().get(valueKey));

    assertEquals(2, context.dailyEmaWindow().fastBars().size());
    assertEquals(
        new BigDecimal("110"), context.dailyEmaWindow().fastBars().getLast().get(valueKey));
    assertEquals(2, context.dailyEmaWindow().mediumBars().size());
    assertEquals(2, context.dailyEmaWindow().slowBars().size());

    assertEquals(1, context.dailyVolumeSmaBars().size());
    assertEquals(1, context.dailyCandles().size());
    assertEquals(new BigDecimal("2100000"), context.dailyCandles().getLast().volume());
    assertEquals(List.of(CandlestickPattern.HAMMER), context.dailyCandlestickPatterns());
    assertEquals(DowTrend.DOWNTREND, context.dailyTrend());
    assertEquals(new BigDecimal("80"), context.oscillatorBands().stochasticUpperBand());
    assertEquals(new BigDecimal("30"), context.oscillatorBands().rsiLowerBand());
  }

  @Test
  void testBuildContextReturnsEmptyDailyListsWhenDateMissing() {
    TradeDecisionSeriesBundle emptySeries =
        new TradeDecisionSeriesBundle(
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>(),
            new TreeMap<>());

    TradeDecisionContext context =
        TradeDecisionContextBuilder.buildContext(
            LocalDate.of(2026, 11, 26), DEFAULT_BANDS, emptySeries);

    assertTrue(context.weeklyMacdBars().isEmpty());
    assertTrue(context.dailyStochasticBars().isEmpty());
    assertTrue(context.dailyRsiBars().isEmpty());
    assertTrue(context.dailyEmaWindow().fastBars().isEmpty());
    assertTrue(context.dailyVolumeSmaBars().isEmpty());
    assertTrue(context.dailyCandles().isEmpty());
    assertTrue(context.dailyCandlestickPatterns().isEmpty());
    assertNull(context.dailyTrend());
  }
}
