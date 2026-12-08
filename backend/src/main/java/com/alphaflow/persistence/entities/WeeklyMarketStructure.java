package com.alphaflow.persistence.entities;

import com.alphaflow.persistence.enums.DowTrend;
import com.alphaflow.persistence.enums.SwingType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(
    name = "weekly_market_structures",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_weekly_market_structures_ticker_date",
          columnNames = {"ticker_id", "price_date"})
    })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "ticker")
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class WeeklyMarketStructure {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE)
  @Column(name = "weekly_market_structure_id")
  private Long weeklyMarketStructureId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "ticker_id", nullable = false)
  @EqualsAndHashCode.Include
  private Ticker ticker;

  @Column(name = "price_date", nullable = false)
  @EqualsAndHashCode.Include
  private LocalDate priceDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "trend", length = 16, nullable = false)
  private DowTrend trend;

  @Enumerated(EnumType.STRING)
  @Column(name = "swing_type", length = 8)
  private SwingType swingType;

  @Column(name = "swing_price", precision = 18, scale = 4)
  private BigDecimal swingPrice;

  @Column(name = "atr_at_swing", precision = 18, scale = 4)
  private BigDecimal atrAtSwing;

  @Column(name = "swing_confirmed_date")
  private LocalDate swingConfirmedDate;
}
