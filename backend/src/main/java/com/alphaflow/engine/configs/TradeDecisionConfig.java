package com.alphaflow.engine.configs;

import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Externalized indicator threshold configuration for trade decision rule evaluation. All values
 * must be explicitly supplied via application properties with no silent defaults.
 */
@Configuration
@ConfigurationProperties(prefix = "alphaflow.trade-decision")
@Getter
@Setter
@Slf4j
public class TradeDecisionConfig {

  private BigDecimal stochasticUpperBand;
  private BigDecimal stochasticLowerBand;
  private BigDecimal rsiUpperBand;
  private BigDecimal rsiLowerBand;

  @PostConstruct
  public void validate() {
    if (stochasticLowerBand != null
        && stochasticUpperBand != null
        && stochasticLowerBand.compareTo(stochasticUpperBand) < 0) {
      log.debug(
          "Validated Stochastic bands: lower={}, upper={}",
          stochasticLowerBand,
          stochasticUpperBand);
    } else {
      log.error(
          "Invalid Stochastic band configuration: lower={}, upper={}",
          stochasticLowerBand,
          stochasticUpperBand);
      throw new IllegalStateException(
          "alphaflow.trade-decision.stochastic-lower-band and stochastic-upper-band must be"
              + " configured with lower < upper");
    }

    if (rsiLowerBand != null && rsiUpperBand != null && rsiLowerBand.compareTo(rsiUpperBand) < 0) {
      log.debug("Validated RSI bands: lower={}, upper={}", rsiLowerBand, rsiUpperBand);
    } else {
      log.error("Invalid RSI band configuration: lower={}, upper={}", rsiLowerBand, rsiUpperBand);
      throw new IllegalStateException(
          "alphaflow.trade-decision.rsi-lower-band and rsi-upper-band must be configured with"
              + " lower < upper");
    }
  }
}
