package com.alphaflow.engine.calculators.cache;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import com.alphaflow.persistence.repositories.IndicatorDefinitionRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IndicatorDefinitionsTest {

  @Test
  void testGetUniqueDefinitionAndSortedByPeriod() {
    IndicatorDefinitionRepository repository = mock(IndicatorDefinitionRepository.class);
    IndicatorDefinition macdClose = def(10L, IndicatorType.MACD, PriceSource.CLOSE, Map.of());
    IndicatorDefinition macdVol = def(11L, IndicatorType.MACD, PriceSource.VOLUME, Map.of());
    IndicatorDefinition ema26 =
        def(43L, IndicatorType.EMA, PriceSource.CLOSE, Map.of(IndicatorParamKey.PERIOD.getValue(), 26));
    IndicatorDefinition ema5 =
        def(41L, IndicatorType.EMA, PriceSource.CLOSE, Map.of(IndicatorParamKey.PERIOD.getValue(), 5));
    IndicatorDefinition ema13 =
        def(42L, IndicatorType.EMA, PriceSource.CLOSE, Map.of(IndicatorParamKey.PERIOD.getValue(), 13));
    IndicatorDefinition emaVol =
        def(44L, IndicatorType.EMA, PriceSource.VOLUME, Map.of(IndicatorParamKey.PERIOD.getValue(), 10));

    when(repository.findAll()).thenReturn(List.of(macdClose, macdVol, ema26, ema5, ema13, emaVol));
    IndicatorDefinitions cache = new IndicatorDefinitions(repository);
    cache.init();

    assertEquals(6, cache.getDefinitions().size());
    assertEquals(10L, cache.getUniqueDefinition(IndicatorType.MACD, PriceSource.CLOSE).getIndicatorDefinitionId());
    List<IndicatorDefinition> sortedEmas =
        cache.getDefinitionsSortedByPeriod(IndicatorType.EMA, PriceSource.CLOSE, 3);
    assertEquals(List.of(41L, 42L, 43L), sortedEmas.stream().map(IndicatorDefinition::getIndicatorDefinitionId).toList());

    // Fail-fast on missing/wrong count or missing period param
    assertThrows(
        IllegalStateException.class,
        () -> cache.getUniqueDefinition(IndicatorType.RSI, PriceSource.CLOSE));
    assertThrows(
        IllegalStateException.class,
        () -> cache.getDefinitionsSortedByPeriod(IndicatorType.EMA, PriceSource.CLOSE, 2));

    IndicatorDefinition missingPeriod = def(45L, IndicatorType.EMA, PriceSource.CLOSE, Map.of());
    cache.setCachedDefinitions(List.of(ema5, ema13, missingPeriod));
    assertThrows(
        IllegalStateException.class,
        () -> cache.getDefinitionsSortedByPeriod(IndicatorType.EMA, PriceSource.CLOSE, 3));
  }

  private IndicatorDefinition def(
      Long id, IndicatorType type, PriceSource source, Map<String, Integer> params) {
    return IndicatorDefinition.builder()
        .indicatorDefinitionId(id)
        .indicatorType(type)
        .source(source)
        .params(params)
        .build();
  }
}
