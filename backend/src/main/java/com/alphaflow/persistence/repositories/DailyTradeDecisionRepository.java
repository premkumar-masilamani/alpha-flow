package com.alphaflow.persistence.repositories;

import com.alphaflow.common.enums.TradeAction;
import com.alphaflow.persistence.entities.DailyTradeDecision;
import com.alphaflow.persistence.entities.Ticker;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DailyTradeDecisionRepository extends JpaRepository<DailyTradeDecision, Long> {

  @Query(
      """
      SELECT CASE WHEN COUNT(tk) > 0 THEN true ELSE false END
      FROM Ticker tk
      WHERE tk.isActive = true
        AND tk.isStale = false
        AND EXISTS (SELECT 1 FROM DailyIndicator di WHERE di.ticker = tk)
        AND EXISTS (SELECT 1 FROM WeeklyIndicator wi WHERE wi.ticker = tk)
        AND (
          NOT EXISTS (SELECT 1 FROM DailyTradeDecision dtd WHERE dtd.ticker = tk)
          OR (SELECT MAX(dtd.priceDate) FROM DailyTradeDecision dtd WHERE dtd.ticker = tk) <
             (SELECT MAX(di.priceDate) FROM DailyIndicator di WHERE di.ticker = tk)
          OR (:isTradingWeekday = true AND (SELECT MAX(dtd.priceDate) FROM DailyTradeDecision dtd WHERE dtd.ticker = tk) >= :currentWeekMonday)
        )
      """)
  boolean hasPendingTradeDecisions(
      @Param("currentWeekMonday") LocalDate currentWeekMonday,
      @Param("isTradingWeekday") boolean isTradingWeekday);

  default boolean hasPendingTradeDecisions() {
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    DayOfWeek dayOfWeek = today.getDayOfWeek();
    boolean isTradingWeekday = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY;
    LocalDate currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    return hasPendingTradeDecisions(currentWeekMonday, isTradingWeekday);
  }

  @Query(
      """
      SELECT tk
      FROM Ticker tk
      WHERE tk.isActive = true
        AND tk.isStale = false
        AND EXISTS (SELECT 1 FROM DailyIndicator di WHERE di.ticker = tk)
        AND EXISTS (SELECT 1 FROM WeeklyIndicator wi WHERE wi.ticker = tk)
        AND (
          NOT EXISTS (SELECT 1 FROM DailyTradeDecision dtd WHERE dtd.ticker = tk)
          OR (SELECT MAX(dtd.priceDate) FROM DailyTradeDecision dtd WHERE dtd.ticker = tk) <
             (SELECT MAX(di.priceDate) FROM DailyIndicator di WHERE di.ticker = tk)
          OR (:isTradingWeekday = true AND (SELECT MAX(dtd.priceDate) FROM DailyTradeDecision dtd WHERE dtd.ticker = tk) >= :currentWeekMonday)
        )
      """)
  List<Ticker> findTickersWithPendingTradeDecisions(
      @Param("currentWeekMonday") LocalDate currentWeekMonday,
      @Param("isTradingWeekday") boolean isTradingWeekday);

  default List<Ticker> findTickersWithPendingTradeDecisions() {
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    DayOfWeek dayOfWeek = today.getDayOfWeek();
    boolean isTradingWeekday = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY;
    LocalDate currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    return findTickersWithPendingTradeDecisions(currentWeekMonday, isTradingWeekday);
  }

  Optional<DailyTradeDecision> findTopByTickerOrderByPriceDateDesc(Ticker ticker);

  Page<DailyTradeDecision> findByTickerOrderByPriceDateDesc(Ticker ticker, Pageable pageable);

  @Query(
      """
      SELECT dtd.ticker.tickerId, dtd.decision
      FROM DailyTradeDecision dtd
      WHERE dtd.ticker.isActive = true
        AND dtd.priceDate = (
          SELECT MAX(sub.priceDate)
          FROM DailyTradeDecision sub
          WHERE sub.ticker = dtd.ticker
        )
      """)
  List<Object[]> findLatestDecisionPerActiveTickerQuery();

  default Map<Long, TradeAction> findLatestDecisionPerActiveTicker() {
    return findLatestDecisionPerActiveTickerQuery().stream()
        .collect(
            Collectors.toMap(
                row -> (Long) row[0],
                row -> (TradeAction) row[1],
                (left, right) -> left));
  }

  @Modifying
  @Query("DELETE FROM DailyTradeDecision dtd WHERE dtd.ticker = :ticker")
  void deleteByTicker(@Param("ticker") Ticker ticker);
}
