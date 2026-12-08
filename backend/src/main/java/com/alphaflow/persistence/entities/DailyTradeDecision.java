package com.alphaflow.persistence.entities;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.common.enums.TradeConviction;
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
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(
    name = "daily_trade_decisions",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_daily_trade_decisions_ticker_date",
          columnNames = {"ticker_id", "price_date"})
    })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "ticker")
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class DailyTradeDecision {

  @Id
  @GeneratedValue(strategy = GenerationType.SEQUENCE)
  @Column(name = "daily_trade_decision_id")
  private Long dailyTradeDecisionId;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "ticker_id", nullable = false)
  @EqualsAndHashCode.Include
  private Ticker ticker;

  @Column(name = "price_date", nullable = false)
  @EqualsAndHashCode.Include
  private LocalDate priceDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "decision", length = 16, nullable = false)
  private TradeAction decision;

  @Enumerated(EnumType.STRING)
  @Column(name = "conviction", length = 16)
  private TradeConviction conviction;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "rule_details", nullable = false)
  private List<TradeRuleDetail> ruleDetails;
}
