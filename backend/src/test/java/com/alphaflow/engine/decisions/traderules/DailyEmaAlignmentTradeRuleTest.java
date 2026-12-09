package com.alphaflow.engine.decisions.traderules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeRuleCondition;
import com.alphaflow.common.enums.TradeRuleValueKey;
import com.alphaflow.engine.decisions.EmaSeriesWindow;
import com.alphaflow.engine.decisions.OscillatorBands;
import com.alphaflow.engine.decisions.TradeDecisionContext;
import com.alphaflow.engine.decisions.TradeRuleResult;
import com.alphaflow.persistence.enums.IndicatorValueKey;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DailyEmaAlignmentTradeRuleTest {

  private static final LocalDate EVAL_DATE = LocalDate.of(2026, 11, 27);
  private static final OscillatorBands DEFAULT_BANDS =
      new OscillatorBands(
          new BigDecimal("80"), new BigDecimal("20"), new BigDecimal("70"), new BigDecimal("30"));

  private final DailyEmaAlignmentTradeRule rule = new DailyEmaAlignmentTradeRule();

  @Test
  void testGoldenCrossoverAlignmentReturnsBuy() {
    // 5 > 13 > 26 (all 3 EMAs positively aligned)
    TradeDecisionContext context =
        contextWith(
            bars("108", "109", "110", "112"),
            bars("104", "105", "106", "107"),
            bars("100", "100", "101", "102"));
    TradeRuleResult result = rule.evaluate(context);

    assertTrue(result.sufficientData());
    assertEquals(TradeAction.BUY, result.action());
    assertEquals(TradeRuleCondition.EMA_GOLDEN_CROSSOVER.name(), result.condition());
    assertEquals(new BigDecimal("112"), result.values().get(TradeRuleValueKey.EMA_FAST.getValue()));
    assertEquals(
        new BigDecimal("107"), result.values().get(TradeRuleValueKey.EMA_MEDIUM.getValue()));
    assertEquals(new BigDecimal("102"), result.values().get(TradeRuleValueKey.EMA_SLOW.getValue()));
    assertEquals(3, result.values().size());
  }

  @Test
  void testPositiveCrossoverWithMediumOrSlowWithinLast3CandlesReturnsBuy() {
    // 5 EMA crosses above 13 EMA within last 3 candles while still below 26 EMA -> BUY
    TradeRuleResult pcoMedium =
        rule.evaluate(
            contextWith(
                bars("98", "99", "101", "102"),
                bars("100", "100", "100", "100"),
                bars("110", "110", "110", "110")));
    assertTrue(pcoMedium.sufficientData());
    assertEquals(TradeAction.BUY, pcoMedium.action());
    assertEquals(TradeRuleCondition.EMA_POSITIVE_CROSSOVER.name(), pcoMedium.condition());

    // 5 EMA crosses above 26 EMA on latest candle while still below 13 EMA -> BUY
    TradeRuleResult pcoSlow =
        rule.evaluate(
            contextWith(
                bars("97", "98", "100", "102"),
                bars("110", "110", "110", "110"),
                bars("100", "100", "100", "100")));
    assertTrue(pcoSlow.sufficientData());
    assertEquals(TradeAction.BUY, pcoSlow.action());
    assertEquals(TradeRuleCondition.EMA_POSITIVE_CROSSOVER.name(), pcoSlow.condition());
  }

  @Test
  void testDeathCrossoverAlignmentReturnsSell() {
    // 5 < 13 < 26 (all 3 EMAs negatively aligned)
    TradeRuleResult result =
        rule.evaluate(
            contextWith(
                bars("95", "94", "93", "90"),
                bars("100", "100", "99", "98"),
                bars("105", "105", "105", "105")));
    assertTrue(result.sufficientData());
    assertEquals(TradeAction.SELL, result.action());
    assertEquals(TradeRuleCondition.EMA_DEATH_CROSSOVER.name(), result.condition());
  }

  @Test
  void testNegativeCrossoverWithMediumOrSlowWithinLast3CandlesReturnsSell() {
    // 5 EMA crosses below 13 EMA within last 3 candles while still above 26 EMA -> SELL
    TradeRuleResult ncoMedium =
        rule.evaluate(
            contextWith(
                bars("105", "102", "99", "98"),
                bars("100", "100", "100", "100"),
                bars("90", "90", "90", "90")));
    assertTrue(ncoMedium.sufficientData());
    assertEquals(TradeAction.SELL, ncoMedium.action());
    assertEquals(TradeRuleCondition.EMA_NEGATIVE_CROSSOVER.name(), ncoMedium.condition());

    // 5 EMA crosses below 26 EMA on latest candle while still above 13 EMA -> SELL
    TradeRuleResult ncoSlow =
        rule.evaluate(
            contextWith(
                bars("104", "103", "100", "98"),
                bars("90", "90", "90", "90"),
                bars("100", "100", "100", "100")));
    assertTrue(ncoSlow.sufficientData());
    assertEquals(TradeAction.SELL, ncoSlow.action());
    assertEquals(TradeRuleCondition.EMA_NEGATIVE_CROSSOVER.name(), ncoSlow.condition());
  }

  @Test
  void testUnalignedWithoutRecentCrossoverOrWithConflictingCrossoversReturnsHold() {
    // 5 > 26 > 13 without a recent crossover -> not Golden Crossover -> HOLD
    TradeRuleResult unalignedBull =
        rule.evaluate(
            contextWith(
                bars("110", "110", "110", "110"),
                bars("100", "100", "100", "100"),
                bars("105", "105", "105", "105")));
    assertTrue(unalignedBull.sufficientData());
    assertEquals(TradeAction.HOLD, unalignedBull.action());
    assertNull(unalignedBull.condition());

    // 5 < 26 < 13 without a recent crossover -> not Death Crossover -> HOLD
    TradeRuleResult unalignedBear =
        rule.evaluate(
            contextWith(
                bars("95", "95", "95", "95"),
                bars("105", "105", "105", "105"),
                bars("100", "100", "100", "100")));
    assertTrue(unalignedBear.sufficientData());
    assertEquals(TradeAction.HOLD, unalignedBear.action());
    assertNull(unalignedBear.condition());

    // 5 EMA equal to 13 and 26 -> HOLD
    TradeRuleResult equalAll =
        rule.evaluate(
            contextWith(
                bars("100", "100", "100", "100"),
                bars("100", "100", "100", "100"),
                bars("100", "100", "100", "100")));
    assertTrue(equalAll.sufficientData());
    assertEquals(TradeAction.HOLD, equalAll.action());
    assertNull(equalAll.condition());

    // Conflicting signals: 5 EMA had PCO with 13 AND NCO with 26 in last 3 candles -> HOLD
    TradeRuleResult conflicting =
        rule.evaluate(
            contextWith(
                bars("99", "106", "104", "103"),
                bars("100", "100", "100", "100"),
                bars("105", "105", "105", "105")));
    assertTrue(conflicting.sufficientData());
    assertEquals(TradeAction.HOLD, conflicting.action());
    assertNull(conflicting.condition());
  }

  @Test
  void testInsufficientBarsOrMissingKeysReturnInsufficient() {
    List<Map<String, BigDecimal>> fourBars = bars("100", "101", "102", "103");
    List<Map<String, BigDecimal>> threeBars = bars("100", "101", "102");

    assertFalse(rule.evaluate(contextWith(threeBars, fourBars, fourBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(fourBars, threeBars, fourBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(fourBars, fourBars, threeBars)).sufficientData());

    List<Map<String, BigDecimal>> missingValue =
        List.of(bar("100"), bar("101"), Map.of(), bar("103"));
    assertFalse(rule.evaluate(contextWith(missingValue, fourBars, fourBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(fourBars, missingValue, fourBars)).sufficientData());
    assertFalse(rule.evaluate(contextWith(fourBars, fourBars, missingValue)).sufficientData());
  }

  private TradeDecisionContext contextWith(
      List<Map<String, BigDecimal>> fastBars,
      List<Map<String, BigDecimal>> mediumBars,
      List<Map<String, BigDecimal>> slowBars) {
    return new TradeDecisionContext(
        EVAL_DATE,
        List.of(),
        List.of(),
        List.of(),
        new EmaSeriesWindow(fastBars, mediumBars, slowBars),
        List.of(),
        List.of(),
        List.of(),
        null,
        DEFAULT_BANDS);
  }

  private List<Map<String, BigDecimal>> bars(String... values) {
    return java.util.Arrays.stream(values).map(this::bar).toList();
  }

  private Map<String, BigDecimal> bar(String value) {
    return Map.of(IndicatorValueKey.VALUE.getValue(), new BigDecimal(value));
  }
}
