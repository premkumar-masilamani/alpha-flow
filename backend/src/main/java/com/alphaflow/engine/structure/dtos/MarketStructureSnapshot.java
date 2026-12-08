package com.alphaflow.engine.structure.dtos;

import com.alphaflow.persistence.enums.DowTrend;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Immutable snapshot of persisted confirmed Dow-ATR swing pivots and their corresponding
 * point-in-time Dow Theory trends indexed by pivot date.
 *
 * @param swings confirmed swing pivots ordered chronologically and mapped to bar indices
 * @param trendsByDate point-in-time {@link DowTrend} recorded on each swing pivot date
 */
public record MarketStructureSnapshot(
    List<SwingPoint> swings, Map<LocalDate, DowTrend> trendsByDate) {}
