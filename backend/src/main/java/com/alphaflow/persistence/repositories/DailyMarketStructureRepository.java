package com.alphaflow.persistence.repositories;

import com.alphaflow.persistence.entities.DailyMarketStructure;
import com.alphaflow.persistence.entities.Ticker;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface DailyMarketStructureRepository extends JpaRepository<DailyMarketStructure, Long> {

  @Query(
      """
      SELECT CASE WHEN COUNT(tk) > 0 THEN true ELSE false END
      FROM Ticker tk
      WHERE tk.isActive = true
        AND tk.isStale = false
        AND EXISTS (SELECT 1 FROM DailyPrice dp WHERE dp.ticker = tk)
        AND (
          NOT EXISTS (SELECT 1 FROM DailyMarketStructure dms WHERE dms.ticker = tk)
          OR (SELECT MAX(dms.priceDate) FROM DailyMarketStructure dms WHERE dms.ticker = tk) <
             (SELECT MAX(dp.priceDate) FROM DailyPrice dp WHERE dp.ticker = tk)
        )
      """)
  boolean hasPendingDailyMarketStructures();

  @Query(
      """
      SELECT tk
      FROM Ticker tk
      WHERE tk.isActive = true
        AND tk.isStale = false
        AND EXISTS (SELECT 1 FROM DailyPrice dp WHERE dp.ticker = tk)
        AND (
          NOT EXISTS (SELECT 1 FROM DailyMarketStructure dms WHERE dms.ticker = tk)
          OR (SELECT MAX(dms.priceDate) FROM DailyMarketStructure dms WHERE dms.ticker = tk) <
             (SELECT MAX(dp.priceDate) FROM DailyPrice dp WHERE dp.ticker = tk)
        )
      """)
  List<Ticker> findTickersWithPendingDailyMarketStructures();

  List<DailyMarketStructure> findByTickerOrderByPriceDateAsc(Ticker ticker);

  @Query(
      """
      SELECT dms
      FROM DailyMarketStructure dms
      WHERE dms.ticker = :ticker
        AND dms.priceDate >= :from
        AND dms.priceDate <= :to
      ORDER BY dms.priceDate ASC
      """)
  List<DailyMarketStructure> findSeriesBetween(
      @Param("ticker") Ticker ticker, @Param("from") LocalDate from, @Param("to") LocalDate to);

  @Query(
      """
      SELECT dms
      FROM DailyMarketStructure dms
      WHERE dms.ticker = :ticker
        AND dms.swingType IS NOT NULL
      ORDER BY dms.priceDate ASC
      """)
  List<DailyMarketStructure> findSwingsByTickerOrderByPriceDateAsc(@Param("ticker") Ticker ticker);

  @Modifying
  @Query("DELETE FROM DailyMarketStructure dms WHERE dms.ticker = :ticker")
  void deleteByTicker(@Param("ticker") Ticker ticker);
}
