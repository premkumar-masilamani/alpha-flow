package com.alphaflow.engine.calculators.cache;

import com.alphaflow.persistence.entities.IndicatorDefinition;
import com.alphaflow.persistence.enums.IndicatorParamKey;
import com.alphaflow.persistence.enums.IndicatorType;
import com.alphaflow.persistence.enums.PriceSource;
import com.alphaflow.persistence.repositories.IndicatorDefinitionRepository;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class IndicatorDefinitions {

  private static final Logger logger = LoggerFactory.getLogger(IndicatorDefinitions.class);

  private final IndicatorDefinitionRepository indicatorDefinitionRepository;
  private final List<IndicatorDefinition> cachedDefinitions = new ArrayList<>();

  @Autowired
  public IndicatorDefinitions(IndicatorDefinitionRepository indicatorDefinitionRepository) {
    this.indicatorDefinitionRepository = indicatorDefinitionRepository;
  }

  @PostConstruct
  public void init() {
    loadFromDatabase();
  }

  public synchronized void loadFromDatabase() {
    logger.info("Loading indicator definitions from database...");
    List<IndicatorDefinition> all = indicatorDefinitionRepository.findAll();

    cachedDefinitions.clear();
    cachedDefinitions.addAll(all);
    logger.info("Successfully loaded and cached {} indicator definitions.", all.size());
  }

  public List<IndicatorDefinition> getDefinitions() {
    return new ArrayList<>(cachedDefinitions);
  }

  public IndicatorDefinition getUniqueDefinition(IndicatorType indicatorType, PriceSource source) {
    List<IndicatorDefinition> matches =
        cachedDefinitions.stream()
            .filter(
                definition ->
                    definition.getIndicatorType() == indicatorType
                        && definition.getSource() == source)
            .toList();
    if (matches.size() == 1) {
      return matches.getFirst();
    } else {
      throw new IllegalStateException(
          "Expected exactly 1 indicator definition for "
              + indicatorType
              + " on "
              + source
              + ", found "
              + matches.size());
    }
  }

  public List<IndicatorDefinition> getDefinitionsSortedByPeriod(
      IndicatorType indicatorType, PriceSource source, int expectedCount) {
    List<IndicatorDefinition> matches =
        cachedDefinitions.stream()
            .filter(
                definition ->
                    definition.getIndicatorType() == indicatorType
                        && definition.getSource() == source)
            .toList();
    if (matches.size() == expectedCount) {
      return matches.stream()
          .sorted(Comparator.comparingInt(IndicatorDefinitions::requirePeriod))
          .toList();
    } else {
      throw new IllegalStateException(
          "Expected exactly "
              + expectedCount
              + " indicator definitions for "
              + indicatorType
              + " on "
              + source
              + ", found "
              + matches.size());
    }
  }

  public synchronized void setCachedDefinitions(List<IndicatorDefinition> definitions) {
    this.cachedDefinitions.clear();
    this.cachedDefinitions.addAll(definitions);
  }

  private static int requirePeriod(IndicatorDefinition definition) {
    Integer period = definition.getParams().get(IndicatorParamKey.PERIOD.getValue());
    if (period != null) {
      return period;
    } else {
      throw new IllegalStateException(
          "Missing required param '"
              + IndicatorParamKey.PERIOD.getValue()
              + "' in indicator definition "
              + definition.getIndicatorType());
    }
  }
}
