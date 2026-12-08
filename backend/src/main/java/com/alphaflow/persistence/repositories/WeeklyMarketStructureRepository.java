package com.alphaflow.persistence.repositories;

import com.alphaflow.persistence.entities.Ticker;
import com.alphaflow.persistence.entities.WeeklyMarketStructure;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface WeeklyMarketStructureRepository
    extends JpaRepository<WeeklyMarketStructure, Long> {

  @Query(
      """
      SELECT CASE WHEN COUNT(tk) > 0 THEN true ELSE false END
      FROM Ticker tk
      WHERE tk.isActive = true
        AND tk.isStale = false
        AND EXISTS (SELECT 1 FROM WeeklyPrice wp WHERE wp.ticker = tk)
        AND (
          NOT EXISTS (SELECT 1 FROM WeeklyMarketStructure wms WHERE wms.ticker = tk)
          OR (SELECT MAX(wms.priceDate) FROM WeeklyMarketStructure wms WHERE wms.ticker = tk) <
             (SELECT MAX(wp.priceDate) FROM WeeklyPrice wp WHERE wp.ticker = tk)
          OR (:isTradingWeekday = true
              AND (SELECT MAX(wp.priceDate) FROM WeeklyPrice wp WHERE wp.ticker = tk) = :currentWeekMonday)
        )
      """)
  boolean hasPendingWeeklyMarketStructures(
      @Param("currentWeekMonday") LocalDate currentWeekMonday,
      @Param("isTradingWeekday") boolean isTradingWeekday);

  default boolean hasPendingWeeklyMarketStructures() {
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    DayOfWeek dayOfWeek = today.getDayOfWeek();
    boolean isTradingWeekday = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY;
    LocalDate currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    return hasPendingWeeklyMarketStructures(currentWeekMonday, isTradingWeekday);
  }

  @Query(
      """
      SELECT tk
      FROM Ticker tk
      WHERE tk.isActive = true
        AND tk.isStale = false
        AND EXISTS (SELECT 1 FROM WeeklyPrice wp WHERE wp.ticker = tk)
        AND (
          NOT EXISTS (SELECT 1 FROM WeeklyMarketStructure wms WHERE wms.ticker = tk)
          OR (SELECT MAX(wms.priceDate) FROM WeeklyMarketStructure wms WHERE wms.ticker = tk) <
             (SELECT MAX(wp.priceDate) FROM WeeklyPrice wp WHERE wp.ticker = tk)
          OR (:isTradingWeekday = true
              AND (SELECT MAX(wp.priceDate) FROM WeeklyPrice wp WHERE wp.ticker = tk) = :currentWeekMonday)
        )
      """)
  List<Ticker> findTickersWithPendingWeeklyMarketStructures(
      @Param("currentWeekMonday") LocalDate currentWeekMonday,
      @Param("isTradingWeekday") boolean isTradingWeekday);

  default List<Ticker> findTickersWithPendingWeeklyMarketStructures() {
    LocalDate today = LocalDate.now(ZoneOffset.UTC);
    DayOfWeek dayOfWeek = today.getDayOfWeek();
    boolean isTradingWeekday = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY;
    LocalDate currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    return findTickersWithPendingWeeklyMarketStructures(currentWeekMonday, isTradingWeekday);
  }

  List<WeeklyMarketStructure> findByTickerOrderByPriceDateAsc(Ticker ticker);

  @Query(
      """
      SELECT wms
      FROM WeeklyMarketStructure wms
      WHERE wms.ticker = :ticker
        AND wms.swingType IS NOT NULL
      ORDER BY wms.priceDate ASC
      """)
  List<WeeklyMarketStructure> findSwingsByTickerOrderByPriceDateAsc(@Param("ticker") Ticker ticker);

  Optional<WeeklyMarketStructure> findTopByTickerOrderByPriceDateDesc(Ticker ticker);

  @Modifying
  @Query("DELETE FROM WeeklyMarketStructure wms WHERE wms.ticker = :ticker")
  void deleteByTicker(@Param("ticker") Ticker ticker);
}
