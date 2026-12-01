import { useEffect, useState, useRef, useMemo } from "react";
import axios from "axios";
import Header from "./components/Header";
import Sidebar from "./components/Sidebar";
import Chart from "./components/Chart";
import IndicatorControls from "./components/IndicatorControls";
import PriceSummaryBanner from "./components/PriceSummaryBanner";
import CandlestickPatternModal from "./components/CandlestickPatternModal";
import ChartPatternModal from "./components/ChartPatternModal";
import StaleTickersModal from "./components/StaleTickersModal";
import ErrorBoundary from "./components/ErrorBoundary";
import { getCandlestickPatternDetails } from "./config/candlestickPatterns";
import { getChartPatternDetails } from "./config/chartPatterns";
import { SUPPORT_RESISTANCE_RANGE_PCT, filterSupportResistances } from "./config/supportResistance";
import {
  type DailyCandleData,
  deleteTickerData,
  getCandleData,
  getIndicatorConfigs,
  getIndicatorSeries,
  getTickers,
  type IndicatorConfig,
  type IndicatorSeries,
  getTechnicalAnalysis,
  indicatorKey,
  type Ticker,
  type Timeframe,
  type TechnicalAnalysisData,
  getCandlestickPatterns,
  type CandlestickPatternData,
  type SupportResistanceData,
  getSupportResistances,
  getChartPatterns,
  type ChartPatternData,
  getLatestTradeDecision,
  type LatestTradeDecision,
} from "./services/api";
import {
  Loader2,
  ChevronLeft,
  ChevronRight,
  Info,
  AlertCircle,
  AlertTriangle,
  TrendingUp,
  TrendingDown,
  BookOpen,
} from "lucide-react";

// Percentage change relative to a base price. Returns 0 when the base is zero or
// non-finite, so the UI never renders NaN/Infinity for malformed or zero-open data.
const pctChange = (change: number, base: number): number => {
  if (!base || !Number.isFinite(base)) return 0;
  return (change / base) * 100;
};



const INDICATOR_ORDER = [
  "EMA (5)",
  "EMA (13)",
  "EMA (26)",
  "BB (20)",
  "RSI (14)",
  "Stoch (14,3,3)",
  "MACD (12,26,9)"
];

const STORAGE_KEY_TICKER = "alphaflow_selected_ticker";
const STORAGE_KEY_TAB = "alphaflow_active_tab";
const STORAGE_KEY_TIMEFRAME = "alphaflow_timeframe";

const getInitialTicker = (): string | null => {
  try {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const urlTicker = params.get("ticker");
      if (urlTicker) return urlTicker;
      const savedTicker = localStorage.getItem(STORAGE_KEY_TICKER);
      if (savedTicker) return savedTicker;
    }
  } catch {
    // ignore
  }
  return null;
};

const getInitialTab = (): "overview" | "charts" => {
  try {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const urlTab = params.get("tab");
      if (urlTab === "overview" || urlTab === "charts") {
        return urlTab;
      }
      const savedTab = localStorage.getItem(STORAGE_KEY_TAB);
      if (savedTab === "overview" || savedTab === "charts") {
        return savedTab;
      }
    }
  } catch {
    // ignore
  }
  return "overview";
};

const getInitialTimeframe = (): Timeframe => {
  try {
    if (typeof window !== "undefined") {
      const params = new URLSearchParams(window.location.search);
      const urlTf = params.get("timeframe")?.toUpperCase();
      if (urlTf === "DAILY" || urlTf === "WEEKLY") {
        return urlTf as Timeframe;
      }
      const savedTf = localStorage.getItem(STORAGE_KEY_TIMEFRAME);
      if (savedTf === "DAILY" || savedTf === "WEEKLY") {
        return savedTf as Timeframe;
      }
    }
  } catch {
    // ignore
  }
  return "DAILY";
};

function App() {
  const [tickers, setTickers] = useState<Ticker[]>([]);
  const [selectedTicker, setSelectedTicker] = useState<string | null>(getInitialTicker);
  const [showCandlestickPatterns, setShowCandlestickPatterns] = useState(false);
  const [candlestickPatterns, setCandlestickPatterns] = useState<CandlestickPatternData[]>([]);
  const [showSupportResistance, setShowSupportResistance] = useState(false);
  const [supportResistances, setSupportResistances] = useState<SupportResistanceData[]>([]);
  const [showChartPatterns, setShowChartPatterns] = useState(false);
  const [chartPatterns, setChartPatterns] = useState<ChartPatternData[]>([]);
  const [analysisData, setAnalysisData] = useState<TechnicalAnalysisData | null>(null);
  const [analysisError, setAnalysisError] = useState<"stale" | "server" | null>(null);
  const [overviewPatterns, setOverviewPatterns] = useState<CandlestickPatternData[]>([]);
  const [overviewChartPatterns, setOverviewChartPatterns] = useState<ChartPatternData[]>([]);
  const [recentDailyCandles, setRecentDailyCandles] = useState<DailyCandleData[]>([]);
  const [latestTradeDecision, setLatestTradeDecision] = useState<LatestTradeDecision | null>(null);
  const [tradeDecisionLoading, setTradeDecisionLoading] = useState(false);
  const [tradeDecisionError, setTradeDecisionError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  // Timeframe and Indicators
  const [timeframe, setTimeframe] = useState<Timeframe>(getInitialTimeframe);
  const [indicatorConfigs, setIndicatorConfigs] = useState<IndicatorConfig[]>(
    [],
  );
  const [chartIndicators, setChartIndicators] = useState<IndicatorSeries[]>([]);
  const [enabledIndicators, setEnabledIndicators] = useState<Set<string>>(
    new Set(),
  );
  const [chartCandleData, setChartCandleData] = useState<DailyCandleData[]>([]);
  const [loadedSymbol, setLoadedSymbol] = useState<string | null>(null);
  const [loadedTimeframe, setLoadedTimeframe] = useState<Timeframe>("DAILY");
  const [page, setPage] = useState(0);
  const [hasMore, setHasMore] = useState(true);
  const [loadingOlder, setLoadingOlder] = useState(false);

  // Layout states
  const [sidebarOpen, setSidebarOpen] = useState(true);
  const [activeTab, setActiveTab] = useState<"overview" | "charts">(getInitialTab);
  const [isCspModalOpen, setIsCspModalOpen] = useState(false);
  const [selectedPatternId, setSelectedPatternId] = useState<string | null>(null);
  const [isCpModalOpen, setIsCpModalOpen] = useState(false);
  const [selectedCpId, setSelectedCpId] = useState<string | null>(null);
  const [isStaleModalOpen, setIsStaleModalOpen] = useState(false);

  const staleTickers = useMemo(() => {
    return tickers.filter((ticker) => Boolean(ticker.isStale));
  }, [tickers]);

  const handleDeleteTickerData = async (symbol: string) => {
    await deleteTickerData(symbol);
    setTickers((prev) =>
      prev.map((ticker) =>
        ticker.symbol === symbol ? { ...ticker, isStale: false } : ticker,
      ),
    );
    if (selectedTickerRef.current === symbol) {
      setChartCandleData([]);
      setChartIndicators([]);
      setSupportResistances([]);
      setCandlestickPatterns([]);
      setChartPatterns([]);
      setAnalysisData(null);
      setOverviewPatterns([]);
      setOverviewChartPatterns([]);
      setRecentDailyCandles([]);
      setLatestTradeDecision(null);
      setTradeDecisionError(null);
      setAnalysisError("stale");
    }
  };

  const selectedTickerObj = useMemo(() => {
    return tickers.find((t) => t.symbol === selectedTicker);
  }, [tickers, selectedTicker]);

  const selectedTickerName = selectedTickerObj?.name;

  const filteredSupportResistances = useMemo(() => {
    if (chartCandleData.length === 0) {
      return [];
    }
    const latestCandle = chartCandleData[chartCandleData.length - 1];
    return filterSupportResistances(supportResistances, latestCandle, SUPPORT_RESISTANCE_RANGE_PCT);
  }, [supportResistances, chartCandleData]);

  const openCspModal = (patternId?: string | null) => {
    setSelectedPatternId(patternId || null);
    setIsCspModalOpen(true);
  };

  const openCpModal = (patternId?: string | null) => {
    setSelectedCpId(patternId || null);
    setIsCpModalOpen(true);
  };

  const selectedTickerRef = useRef(selectedTicker);
  const timeframeRef = useRef(timeframe);

  useEffect(() => {
    selectedTickerRef.current = selectedTicker;
  }, [selectedTicker]);

  useEffect(() => {
    timeframeRef.current = timeframe;
  }, [timeframe]);

  useEffect(() => {
    if (selectedTicker) {
      try {
        localStorage.setItem(STORAGE_KEY_TICKER, selectedTicker);
      } catch {
        // ignore
      }
      if (typeof window !== "undefined") {
        const url = new URL(window.location.href);
        url.searchParams.set("ticker", selectedTicker);
        window.history.replaceState({}, "", url.toString());
      }
    }
  }, [selectedTicker]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY_TAB, activeTab);
    } catch {
      // ignore
    }
    if (typeof window !== "undefined") {
      const url = new URL(window.location.href);
      url.searchParams.set("tab", activeTab);
      window.history.replaceState({}, "", url.toString());
    }
  }, [activeTab]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY_TIMEFRAME, timeframe);
    } catch {
      // ignore
    }
    if (typeof window !== "undefined") {
      const url = new URL(window.location.href);
      url.searchParams.set("timeframe", timeframe.toLowerCase());
      window.history.replaceState({}, "", url.toString());
    }
  }, [timeframe]);

  const toggleIndicator = (key: string) => {
    setEnabledIndicators((prev) => {
      const next = new Set(prev);
      if (next.has(key)) next.delete(key);
      else next.add(key);
      return next;
    });
  };

  useEffect(() => {
    const fetchTickers = async () => {
      try {
        const data = await getTickers();
        setTickers(data);
        if (data.length > 0) {
          const current = selectedTickerRef.current || getInitialTicker();
          const match = current ? data.find((t) => t.symbol === current) : null;
          if (match) {
            setSelectedTicker(match.symbol);
          } else {
            const btcUsd = data.find((t) => t.symbol === "BTC-USD");
            setSelectedTicker(btcUsd ? btcUsd.symbol : data[0].symbol);
          }
        }
      } catch (error) {
        console.error("Failed to fetch tickers:", error);
      }
    };
    fetchTickers();
  }, []);

  // Discover the configured indicators once
  useEffect(() => {
    getIndicatorConfigs()
      .then(setIndicatorConfigs)
      .catch((error) =>
        console.error("Failed to fetch indicator configs:", error),
      );
  }, []);

  // Set default enabled indicators when timeframe or configs load/change
  useEffect(() => {
    if (indicatorConfigs.length === 0) return;
    if (timeframe === "WEEKLY") {
      const weeklyMacdConfig = indicatorConfigs.find(
        (c) => c.timeframe === "WEEKLY" && c.type === "MACD",
      );
      if (weeklyMacdConfig) {
        setEnabledIndicators(new Set([indicatorKey(weeklyMacdConfig)]));
      } else {
        setEnabledIndicators(new Set());
      }
    } else {
      const dailyEmaConfigs = indicatorConfigs.filter(
        (c) => c.timeframe === "DAILY" && c.type === "EMA",
      );
      const dailyVolSmaConfig = indicatorConfigs.find(
        (c) =>
          c.timeframe === "DAILY" &&
          c.type === "SMA" &&
          c.source === "VOLUME" &&
          c.params === "period=20",
      );
      const defaultEnabled = dailyEmaConfigs.map(indicatorKey);
      if (dailyVolSmaConfig) {
        defaultEnabled.push(indicatorKey(dailyVolSmaConfig));
      }
      setEnabledIndicators(new Set(defaultEnabled));
    }
  }, [timeframe, indicatorConfigs]);

  // Fetch technical analysis data when selectedTicker changes
  useEffect(() => {
    let active = true;
    const fetchData = async () => {
      if (selectedTicker) {
        setLoading(true);
        setAnalysisData(null);
        setAnalysisError(null);
        setOverviewPatterns([]);
        setOverviewChartPatterns([]);
        setRecentDailyCandles([]);

        try {
          const [analysis, patterns, candles] = await Promise.all([
            getTechnicalAnalysis(selectedTicker),
            getCandlestickPatterns(selectedTicker, "DAILY", 0),
            getCandleData(selectedTicker, "DAILY", 0, 100),
          ]);
          let chartPatternsList: ChartPatternData[] = [];
          if (candles.length > 0) {
            const rawDate = candles[candles.length - 1].date;
            const latestDate = rawDate.length >= 10 ? rawDate.substring(0, 10) : rawDate;
            chartPatternsList = await getChartPatterns(selectedTicker, "DAILY", latestDate, [
              "IN_PROGRESS",
              "COMPLETED",
            ]).catch((err) => {
              console.error("Failed to fetch overview chart patterns:", err);
              return [];
            });
          }
          if (active) {
            setAnalysisData(analysis);
            setOverviewPatterns(patterns);
            setRecentDailyCandles(candles);
            setOverviewChartPatterns(chartPatternsList || []);
          }
        } catch (error) {
          console.error("Failed to fetch technical analysis data:", error);
          if (active) {
            setAnalysisData(null);
            setOverviewPatterns([]);
            setOverviewChartPatterns([]);
            setRecentDailyCandles([]);
            const status = axios.isAxiosError(error) ? error.response?.status : undefined;
            setAnalysisError(status === 404 ? "stale" : "server");
          }
        } finally {
          if (active) {
            setLoading(false);
          }
        }
      }
    };
    fetchData();
    return () => {
      active = false;
    };
  }, [selectedTicker]);

  // Fetch latest trade decision independently so failures never block charts or overview
  useEffect(() => {
    let active = true;
    const fetchTradeDecision = async () => {
      if (!selectedTicker) {
        setLatestTradeDecision(null);
        setTradeDecisionError(null);
        setTradeDecisionLoading(false);
        return;
      }
      setTradeDecisionLoading(true);
      setTradeDecisionError(null);
      try {
        const decision = await getLatestTradeDecision(selectedTicker);
        if (active) {
          setLatestTradeDecision(decision);
        }
      } catch (error) {
        console.error("Failed to fetch latest trade decision:", error);
        if (active) {
          setLatestTradeDecision(null);
          setTradeDecisionError("unavailable");
        }
      } finally {
        if (active) {
          setTradeDecisionLoading(false);
        }
      }
    };
    fetchTradeDecision();
    return () => {
      active = false;
    };
  }, [selectedTicker]);

  // Fetch chart candle data and indicator series when selectedTicker or timeframe changes
  useEffect(() => {
    let active = true;
    const fetchChartData = async () => {
      if (!selectedTicker) {
        setChartCandleData([]);
        setChartIndicators([]);
        setLoadedSymbol(null);
        return;
      }
      setLoading(true);
      setChartCandleData([]);
      setChartIndicators([]);
      setSupportResistances([]);
      setLoadedSymbol(null);
      setPage(0);
      setHasMore(true);
      setLoadingOlder(false);
      try {
        const [candles, indicators] = await Promise.all([
          getCandleData(selectedTicker, timeframe, 0),
          getIndicatorSeries(selectedTicker, timeframe, 0),
        ]);

        if (active) {
          setChartCandleData(candles);
          setChartIndicators(indicators);
          // Fetch S&R using the latest candle's date if candles exist
          if (candles.length > 0) {
            const rawDate = candles[candles.length - 1].date;
            const latestDate = rawDate.length >= 10 ? rawDate.substring(0, 10) : rawDate;
            getSupportResistances(selectedTicker, timeframe, latestDate).then((srData) => {
              if (active) setSupportResistances(srData);
            }).catch(err => {
              console.error("Failed to fetch S&R data", err);
              if (active) setSupportResistances([]);
            });
          } else {
            setSupportResistances([]);
          }
          setLoadedSymbol(selectedTicker);
          setLoadedTimeframe(timeframe);
        }
      } catch (error) {
        console.error(
          `Failed to fetch chart data for ${selectedTicker} (${timeframe}):`,
          error,
        );
        if (active) {
          setChartCandleData([]);
          setChartIndicators([]);
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    };
    fetchChartData();
    return () => {
      active = false;
    };
  }, [selectedTicker, timeframe]);

  // Fetch candlestick patterns when selectedTicker, timeframe, or showCandlestickPatterns changes
  useEffect(() => {
    let active = true;
    const fetchCandlestickPatterns = async () => {
      if (!selectedTicker || !showCandlestickPatterns) {
        setCandlestickPatterns([]);
        return;
      }
      try {
        const patterns = await getCandlestickPatterns(selectedTicker, timeframe, 0);
        if (active) {
          setCandlestickPatterns(patterns);
        }
      } catch (error) {
        console.error("Failed to fetch candlestick patterns:", error);
      }
    };
    fetchCandlestickPatterns();
    return () => {
      active = false;
    };
  }, [selectedTicker, timeframe, showCandlestickPatterns]);

  // Fetch chart patterns when selectedTicker, timeframe, showChartPatterns, or active candles change
  useEffect(() => {
    let active = true;
    const fetchChartPatterns = async () => {
      if (!selectedTicker || !showChartPatterns || chartCandleData.length === 0) {
        setChartPatterns([]);
        return;
      }
      try {
        const rawDate = chartCandleData[chartCandleData.length - 1].date;
        const latestDate = rawDate.length >= 10 ? rawDate.substring(0, 10) : rawDate;
        const patterns = await getChartPatterns(selectedTicker, timeframe, latestDate);
        if (active) {
          setChartPatterns(patterns);
        }
      } catch (error) {
        console.error("Failed to fetch chart patterns:", error);
      }
    };
    fetchChartPatterns();
    return () => {
      active = false;
    };
  }, [selectedTicker, timeframe, showChartPatterns, chartCandleData]);

  const handleLoadOlderData = async () => {
    if (loadingOlder || !hasMore || !loadedSymbol) return;
    setLoadingOlder(true);

    const targetTicker = loadedSymbol;
    const targetTimeframe = loadedTimeframe;
    const nextPage = page + 1;

    try {
      const nextCandles = await getCandleData(
        targetTicker,
        targetTimeframe,
        nextPage,
      );
      if (
        selectedTickerRef.current !== targetTicker ||
        timeframeRef.current !== targetTimeframe
      ) {
        return; // Discard stale request
      }

      if (nextCandles.length === 0) {
        setHasMore(false);
        setLoadingOlder(false);
        return;
      }

      const nextIndicators = await getIndicatorSeries(
        targetTicker,
        targetTimeframe,
        nextPage,
      );
      if (
        selectedTickerRef.current !== targetTicker ||
        timeframeRef.current !== targetTimeframe
      ) {
        return; // Discard stale request
      }

      setChartCandleData((prev) => {
        const merged = [...nextCandles, ...prev];
        const unique = Array.from(
          new Map(merged.map((item) => [item.date, item])).values(),
        );
        return unique.sort((a, b) => a.date.localeCompare(b.date));
      });

      setChartIndicators((prev) => {
        return prev.map((oldSeries) => {
          const newSeries = nextIndicators.find(
            (ns) =>
              ns.type === oldSeries.type &&
              ns.source === oldSeries.source &&
              ns.params === oldSeries.params,
          );
          if (!newSeries) return oldSeries;
          const mergedPoints = [...newSeries.points, ...oldSeries.points];
          const uniquePoints = Array.from(
            new Map(mergedPoints.map((p) => [p.date, p])).values(),
          );
          return {
            ...oldSeries,
            points: uniquePoints.sort((a, b) => a.date.localeCompare(b.date)),
          };
        });
      });

      setPage(nextPage);
    } catch (error) {
      console.error("Failed to fetch older data:", error);
    } finally {
      if (
        selectedTickerRef.current === targetTicker &&
        timeframeRef.current === targetTimeframe
      ) {
        setLoadingOlder(false);
      }
    }
  };

  const formatLabel = (label: string): string => {
    return label.replace(/^([A-Za-z]+)\((.*)\)$/, '$1 ($2)');
  };

  const formatSectionDate = (dateStr?: string | null): string => {
    if (!dateStr || dateStr === "N/A") return "N/A";
    const parts = dateStr.split("T")[0].split("-");
    let d: Date;
    if (parts.length === 3) {
      d = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]));
    } else {
      d = new Date(dateStr);
    }
    if (isNaN(d.getTime())) return dateStr;
    const weekday = d.toLocaleDateString("en-US", { weekday: "short" });
    const month = d.toLocaleDateString("en-US", { month: "short" });
    const day = String(d.getDate()).padStart(2, "0");
    const year = d.getFullYear();
    return `${weekday}, ${month} ${day}, ${year}`;
  };

  const renderOverview = () => {
    if (analysisError === "server") {
      return (
        <div className="flex-1 flex flex-col gap-4 p-4 overflow-hidden">
          <PriceSummaryBanner
            ltp={null}
            change={null}
            changePct={null}
            changeSubtitle="(vs prev close)"
            open={null}
            high={null}
            low={null}
            close={null}
            volume={null}
            date={null}
          />
          <div className="flex-1 relative min-h-0 bg-slate-950 border border-slate-800 rounded-lg overflow-hidden flex flex-col items-center justify-center p-8 text-center">
            <div className="max-w-md p-6 bg-slate-900 border border-rose-900/50 rounded-xl shadow-xl space-y-4">
              <div className="mx-auto flex items-center justify-center w-12 h-12 rounded-full bg-rose-500/10 text-rose-400">
                <Info size={24} />
              </div>
              <h3 className="text-lg font-bold text-white">Service Unavailable</h3>
              <p className="text-sm text-slate-400 leading-relaxed">
                Could not reach the backend service for <span className="font-mono text-blue-400 font-semibold">{selectedTicker}</span>.
              </p>
            </div>
          </div>
        </div>
      );
    }

    if (analysisError === "stale" || !analysisData || !analysisData.candle) {
      return (
        <div className="flex-1 flex flex-col gap-4 p-4 overflow-hidden">
          <PriceSummaryBanner
            ltp={null}
            change={null}
            changePct={null}
            changeSubtitle="(vs prev close)"
            open={null}
            high={null}
            low={null}
            close={null}
            volume={null}
            date={null}
          />
          <div className="flex-1 relative min-h-0 bg-slate-950 border border-slate-800 rounded-lg overflow-hidden flex flex-col items-center justify-center p-8">
            {loading ? (
              <div className="flex flex-col items-center justify-center text-slate-500 gap-3">
                <Loader2 className="animate-spin text-blue-500" size={32} />
                <p className="text-sm font-semibold text-slate-400">Loading technical analysis...</p>
              </div>
            ) : (
              <div className="bg-amber-900/20 border border-amber-500/30 rounded-xl p-6 max-w-md w-full text-center">
                <AlertCircle className="text-amber-500 mx-auto mb-4" size={48} />
                <h3 className="text-lg font-bold text-white">Positional Data Unavailable</h3>
                <p className="text-amber-200/70 mt-2 text-sm leading-relaxed">
                  Daily and weekly price data is not available for{" "}
                  <span className="font-mono text-blue-400 font-semibold">{selectedTicker}</span>
                  {selectedTickerName && selectedTickerName !== selectedTicker ? ` (${selectedTickerName})` : ""}.
                </p>
              </div>
            )}
          </div>
        </div>
      );
    }

    const { candle, dailyIndicators, weeklyIndicators } = analysisData;
    const priorDailyCandle =
      chartCandleData.length > 1 ? chartCandleData[chartCandleData.length - 2] : null;
    const overviewChangeBase = priorDailyCandle ? priorDailyCandle.close : candle.open;
    const priceChange =
      overviewChangeBase !== null && overviewChangeBase > 0
        ? candle.close - overviewChangeBase
        : null;
    const priceChangePct =
      priceChange !== null && overviewChangeBase !== null && overviewChangeBase > 0
        ? pctChange(priceChange, overviewChangeBase)
        : null;
    const priceChangeSubtitle = priorDailyCandle ? "(vs prev close)" : "(vs open)";

    const renderRecentPatterns = (patterns: CandlestickPatternData[], candles: DailyCandleData[]) => {
      if (patterns.length === 0) {
        return (
          <div className="bg-slate-900/60 border border-slate-800 rounded-lg overflow-hidden shadow-lg backdrop-blur">
            <div className="px-4 py-3 bg-slate-900/80 border-b border-slate-800 flex justify-between items-center">
              <h2 className="text-base font-bold text-white">Latest Candlestick Pattern</h2>
              <div className="flex items-center gap-3">
                <button
                  onClick={() => openCspModal()}
                  className="text-xs text-blue-400 hover:text-blue-300 hover:underline flex items-center gap-1.5 font-medium transition-colors cursor-pointer"
                >
                  <BookOpen size={14} />
                  All Candlestick Patterns
                </button>
                <span className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono">
                  {formatSectionDate(candle?.date)}
                </span>
              </div>
            </div>
            <div className="p-6 text-center text-slate-500 text-sm italic">
              No candlestick patterns detected recently.
            </div>
          </div>
        );
      }

      // Sort patterns by date descending (newest first) and pick the first one (latest)
      const sortedPatterns = [...patterns].sort((a, b) => b.date.localeCompare(a.date));
      const latestPattern = sortedPatterns[0];

      const isBullish = latestPattern.sentiment.startsWith("BULLISH");
      const isReversal = latestPattern.sentiment.endsWith("REVERSAL");

      // Calculate bars ago relative to the latest daily candle
      let relativeTime = "";
      if (candles.length > 0) {
        const latestCandle = candles[candles.length - 1];
        const latestCandleDate = latestCandle.date.substring(0, 10);
        const latestPatternDate = latestPattern.date.substring(0, 10);
        if (latestPatternDate === latestCandleDate) {
          relativeTime = "today";
        } else {
          const patternIndex = candles.findIndex((c) => c.date.substring(0, 10) === latestPatternDate);
          if (patternIndex !== -1) {
            const barsAgo = candles.length - 1 - patternIndex;
            relativeTime = `${barsAgo} ${barsAgo === 1 ? "bar" : "bars"} ago`;
          }
        }
      }

      const dateText = relativeTime || latestPattern.date;
      const details = getCandlestickPatternDetails(latestPattern);

      return (
        <div className="bg-slate-900/60 border border-slate-800 rounded-lg overflow-hidden shadow-lg backdrop-blur">
          <div className="px-4 py-3 bg-slate-900/80 border-b border-slate-800 flex justify-between items-center">
            <h2 className="text-base font-bold text-white">Latest Candlestick Pattern</h2>
            <div className="flex items-center gap-3">
              <button
                onClick={() => openCspModal(details?.id)}
                className="text-xs text-blue-400 hover:text-blue-300 hover:underline flex items-center gap-1.5 font-medium transition-colors cursor-pointer"
              >
                <BookOpen size={14} />
                All Candlestick Patterns
              </button>
              <span className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono">
                {formatSectionDate(candle?.date)}
              </span>
            </div>
          </div>
          <div className="p-4">
            <div
              className={`relative overflow-hidden p-5 rounded-xl border transition-all duration-300 ${
                isBullish
                  ? "bg-emerald-950/10 border-emerald-900/30 hover:border-emerald-800/50 hover:bg-emerald-950/20"
                  : "bg-rose-950/10 border-rose-900/30 hover:border-rose-800/50 hover:bg-rose-950/20"
              }`}
            >
              {/* Ambient Glow effect */}
              <div
                className={`absolute top-0 right-0 w-32 h-32 -mr-6 -mt-6 rounded-full blur-3xl opacity-15 pointer-events-none ${
                  isBullish ? "bg-emerald-500" : "bg-rose-500"
                }`}
              />

              <div className="flex flex-col lg:flex-row items-start lg:items-center justify-between gap-6 relative z-10">
                <div className="flex flex-col sm:flex-row items-start sm:items-center gap-5 flex-1 min-w-0">
                  {/* Visual SVG Schematic */}
                  {details ? (
                    <div className="shrink-0 flex items-center justify-center">
                      <svg
                        className="w-[150px] h-[130px] rounded-lg shadow-lg border border-slate-800 shrink-0"
                        style={{ background: "#1e1e24" }}
                        viewBox="0 0 150 130"
                        dangerouslySetInnerHTML={{ __html: details.svgMarkup }}
                      />
                    </div>
                  ) : (
                    <div
                      className={`w-14 h-14 shrink-0 flex items-center justify-center rounded-xl font-mono font-black text-lg ${
                        isBullish
                          ? "bg-emerald-500/15 text-emerald-400 border border-emerald-500/20"
                          : "bg-rose-500/15 text-rose-400 border border-rose-500/20"
                      }`}
                    >
                      {latestPattern.shortName}
                    </div>
                  )}

                  {/* Pattern Details Column */}
                  <div className="flex-1 min-w-0 flex flex-col justify-center gap-2">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h4 className="font-extrabold text-white text-base md:text-lg leading-tight">
                        {details ? details.title : latestPattern.longName}
                      </h4>
                      <span
                        className={`text-[10px] px-2 py-0.5 rounded font-bold uppercase tracking-wider flex items-center gap-1 border ${
                          isBullish
                            ? "bg-emerald-500/10 text-emerald-400 border-emerald-500/20"
                            : "bg-rose-500/10 text-rose-400 border-rose-500/20"
                        }`}
                      >
                        {isBullish ? <TrendingUp size={10} /> : <TrendingDown size={10} />}
                        {latestPattern.sentiment.replace("_", " ")}
                      </span>
                      {details && (
                        <span className="bg-slate-800 text-slate-300 px-2 py-0.5 rounded text-[10px] font-mono font-medium border border-slate-700">
                          {details.bars} {details.bars === 1 ? "Bar" : "Bars"}
                        </span>
                      )}
                    </div>

                    {details ? (
                      <div className="text-xs text-slate-300 space-y-1.5 leading-relaxed">
                        <div>
                          <span className="font-semibold text-slate-100 mr-1.5">Structure:</span>
                          <span className="text-slate-300">{details.structure}</span>
                        </div>
                        <div>
                          <span className="font-semibold text-slate-100 mr-1.5">Psychology:</span>
                          <span className="text-slate-400">{details.psychology}</span>
                        </div>
                        <div>
                          <span className="font-semibold text-slate-100 mr-1.5">Outcome:</span>
                          <span className="text-slate-300">{details.outcome}</span>
                        </div>
                      </div>
                    ) : (
                      <p className="text-xs text-slate-400">
                        {isReversal ? "Potential trend reversal signal" : "Potential trend continuation signal"}
                      </p>
                    )}
                  </div>
                </div>

                {/* Right: Detected Indicator */}
                <div className="shrink-0 flex flex-col items-start sm:items-end justify-center self-start sm:self-center lg:self-center">
                  <span className="text-slate-500 text-[11px] font-bold uppercase tracking-wider mb-1">
                    Detected
                  </span>
                  <span className="font-mono text-slate-200 font-semibold text-xs bg-slate-950/80 px-3 py-1.5 rounded-lg border border-slate-800/80 shadow-inner">
                    {dateText}
                  </span>
                </div>
              </div>
            </div>
          </div>
        </div>
      );
    };

    const renderChartPatterns = (patterns: ChartPatternData[], candles: DailyCandleData[]) => {
      if (patterns.length === 0) {
        return (
          <div className="bg-slate-900/60 border border-slate-800 rounded-lg overflow-hidden shadow-lg backdrop-blur">
            <div className="px-4 py-3 bg-slate-900/80 border-b border-slate-800 flex justify-between items-center">
              <h2 className="text-base font-bold text-white">Chart Patterns</h2>
              <div className="flex items-center gap-3">
                <button
                  onClick={() => openCpModal()}
                  className="text-xs text-blue-400 hover:text-blue-300 hover:underline flex items-center gap-1.5 font-medium transition-colors cursor-pointer"
                >
                  <BookOpen size={14} />
                  All Chart Patterns
                </button>
                <span className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono">
                  {formatSectionDate(candle?.date)}
                </span>
              </div>
            </div>
            <div className="p-4 text-center text-slate-500 text-sm italic">
              No active or completed chart patterns detected.
            </div>
          </div>
        );
      }

      // Sort patterns by endDate descending
      const sortedPatterns = [...patterns].sort((a, b) => b.endDate.localeCompare(a.endDate));

      return (
        <div className="bg-slate-900/60 border border-slate-800 rounded-lg overflow-hidden shadow-lg backdrop-blur">
          <div className="px-4 py-3 bg-slate-900/80 border-b border-slate-800 flex justify-between items-center">
            <h2 className="text-base font-bold text-white">Chart Patterns</h2>
            <div className="flex items-center gap-3">
              <button
                onClick={() => openCpModal()}
                className="text-xs text-blue-400 hover:text-blue-300 hover:underline flex items-center gap-1.5 font-medium transition-colors cursor-pointer"
              >
                <BookOpen size={14} />
                All Chart Patterns
              </button>
              <span className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono">
                {formatSectionDate(candle?.date)}
              </span>
            </div>
          </div>
          <div className="p-4 space-y-4">
            {sortedPatterns.map((pattern) => {
              const details = getChartPatternDetails(pattern.patternType) || getChartPatternDetails(pattern.displayName);
              const isBullish = pattern.sentiment.startsWith("BULLISH");
              const isCompleted = pattern.status === "COMPLETED";

              // Calculate relative time relative to candles
              let relativeTime = "";
              if (candles.length > 0) {
                const latestCandle = candles[candles.length - 1];
                const latestCandleDate = latestCandle.date.substring(0, 10);
                const refDate = (pattern.breakoutDate || pattern.endDate).substring(0, 10);
                if (refDate === latestCandleDate) {
                  relativeTime = "today";
                } else {
                  const candleIndex = candles.findIndex((c) => c.date.substring(0, 10) === refDate);
                  if (candleIndex !== -1) {
                    const barsAgo = candles.length - 1 - candleIndex;
                    relativeTime = `${barsAgo} ${barsAgo === 1 ? "bar" : "bars"} ago`;
                  }
                }
              }

              const dateText = relativeTime || pattern.endDate;

              // Price target and stop loss percentage calculations relative to latest close
              const currentClose = candle ? candle.close : null;
              const targetPct =
                currentClose && pattern.targetPrice != null
                  ? pctChange(pattern.targetPrice - currentClose, currentClose)
                  : null;
              const stopLossVal = pattern.stopLossPrice ?? pattern.invalidationPrice ?? null;
              const stopLossPct =
                currentClose && stopLossVal != null
                  ? pctChange(stopLossVal - currentClose, currentClose)
                  : null;

              return (
                <div
                  key={pattern.id || `${pattern.patternType}-${pattern.startDate}`}
                  onClick={() => openCpModal(details?.id || pattern.patternType)}
                  className={`relative overflow-hidden p-5 rounded-xl border transition-all duration-300 cursor-pointer ${
                    isBullish
                      ? "bg-emerald-950/10 border-emerald-900/30 hover:border-emerald-800/50 hover:bg-emerald-950/20"
                      : "bg-rose-950/10 border-rose-900/30 hover:border-rose-800/50 hover:bg-rose-950/20"
                  }`}
                >
                  {/* Ambient Glow */}
                  <div
                    className={`absolute top-0 right-0 w-32 h-32 -mr-6 -mt-6 rounded-full blur-3xl opacity-15 pointer-events-none ${
                      isBullish ? "bg-emerald-500" : "bg-rose-500"
                    }`}
                  />

                  <div className="flex flex-col lg:flex-row items-start lg:items-center justify-between gap-6 relative z-10">
                    <div className="flex flex-col sm:flex-row items-start sm:items-center gap-5 flex-1 min-w-0">
                      {/* Visual Schematic */}
                      {details ? (
                        <div className="shrink-0 flex items-center justify-center">
                          <svg
                            className="w-[150px] h-[130px] rounded-lg shadow-lg border border-slate-800 shrink-0"
                            style={{ background: "#1e1e24" }}
                            viewBox="0 0 150 130"
                            dangerouslySetInnerHTML={{ __html: details.svgMarkup }}
                          />
                        </div>
                      ) : (
                        <div
                          className={`w-14 h-14 shrink-0 flex items-center justify-center rounded-xl font-mono font-black text-lg ${
                            isBullish
                              ? "bg-emerald-500/15 text-emerald-400 border border-emerald-500/20"
                              : "bg-rose-500/15 text-rose-400 border border-rose-500/20"
                          }`}
                        >
                          {pattern.shortName}
                        </div>
                      )}

                      {/* Pattern Details Column */}
                      <div className="flex-1 min-w-0 flex flex-col justify-center gap-2">
                        <div className="flex flex-wrap items-center gap-2.5">
                          <h4 className="font-extrabold text-white text-base md:text-lg leading-tight">
                            {details ? details.title : pattern.displayName}
                          </h4>
                          <span
                            className={`text-[10px] px-2 py-0.5 rounded font-bold uppercase tracking-wider flex items-center gap-1 border ${
                              isBullish
                                ? "bg-emerald-500/10 text-emerald-400 border-emerald-500/20"
                                : "bg-rose-500/10 text-rose-400 border-rose-500/20"
                            }`}
                          >
                            {isBullish ? <TrendingUp size={10} /> : <TrendingDown size={10} />}
                            {pattern.sentiment.replace("_", " ")}
                          </span>
                          <span
                            className={`text-[10px] px-2 py-0.5 rounded font-bold uppercase tracking-wider border ${
                              isCompleted
                                ? "bg-emerald-500/10 text-emerald-400 border-emerald-500/20"
                                : "bg-amber-500/10 text-amber-400 border-amber-500/20"
                            }`}
                          >
                            {isCompleted ? "Breakout Confirmed" : "In Progress"}
                          </span>
                          {details && (
                            <span className="bg-slate-800 text-slate-300 px-2 py-0.5 rounded text-[10px] font-mono font-medium border border-slate-700 capitalize">
                              {details.category}
                            </span>
                          )}
                        </div>

                        {/* Tentative Target & Stop Loss Prices */}
                        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 my-1">
                          <div className="bg-slate-950/70 border border-slate-800 rounded-lg px-3 py-1.5 flex flex-col">
                            <span className="text-[10px] font-semibold uppercase tracking-wider text-emerald-400/80">
                              Tentative Target
                            </span>
                            <div className="flex items-baseline gap-1.5 mt-0.5">
                              <span className="text-sm font-bold font-mono text-emerald-400">
                                {pattern.targetPrice != null
                                  ? `$${Number(pattern.targetPrice).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                                  : "N/A"}
                              </span>
                              {targetPct != null && (
                                <span className="text-[10px] font-bold text-emerald-400/90 font-mono">
                                  ({targetPct >= 0 ? "+" : ""}{targetPct.toFixed(1)}%)
                                </span>
                              )}
                            </div>
                          </div>

                          <div className="bg-slate-950/70 border border-slate-800 rounded-lg px-3 py-1.5 flex flex-col">
                            <span className="text-[10px] font-semibold uppercase tracking-wider text-rose-400/80">
                              Stop Loss
                            </span>
                            <div className="flex items-baseline gap-1.5 mt-0.5">
                              <span className="text-sm font-bold font-mono text-rose-400">
                                {stopLossVal != null
                                  ? `$${Number(stopLossVal).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                                  : "N/A"}
                              </span>
                              {stopLossPct != null && (
                                <span className="text-[10px] font-bold text-rose-400/90 font-mono">
                                  ({stopLossPct >= 0 ? "+" : ""}{stopLossPct.toFixed(1)}%)
                                </span>
                              )}
                            </div>
                          </div>

                          <div className="bg-slate-950/70 border border-slate-800 rounded-lg px-3 py-1.5 flex flex-col">
                            <span className="text-[10px] font-semibold uppercase tracking-wider text-slate-400">
                              Neckline Level
                            </span>
                            <div className="flex items-baseline gap-1.5 mt-0.5">
                              <span className="text-sm font-bold font-mono text-slate-200">
                                {pattern.necklinePrice != null
                                  ? `$${Number(pattern.necklinePrice).toLocaleString(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
                                  : "Pending"}
                              </span>
                            </div>
                          </div>
                        </div>

                        {details ? (
                          <div className="text-xs text-slate-300 space-y-1 leading-relaxed">
                            <div>
                              <span className="font-semibold text-slate-100 mr-1.5">Structure:</span>
                              <span className="text-slate-300">{details.structure}</span>
                            </div>
                            <div>
                              <span className="font-semibold text-slate-100 mr-1.5">Target Rule:</span>
                              <span className="text-slate-400">{details.targetRule}</span>
                            </div>
                          </div>
                        ) : (
                          <p className="text-xs text-slate-400">{pattern.displayName}</p>
                        )}
                      </div>
                    </div>

                    {/* Right: Formation Period & Status */}
                    <div className="shrink-0 flex flex-col items-start sm:items-end justify-center self-start sm:self-center lg:self-center gap-1">
                      <span className="text-slate-500 text-[11px] font-bold uppercase tracking-wider">
                        Formation
                      </span>
                      <span className="font-mono text-slate-300 font-medium text-xs bg-slate-950/80 px-2.5 py-1 rounded border border-slate-800">
                        {pattern.startDate} → {pattern.endDate}
                      </span>
                      {pattern.breakoutDate ? (
                        <span className="text-[11px] text-emerald-400/90 font-mono">
                          Breakout: {pattern.breakoutDate}
                        </span>
                      ) : (
                        <span className="text-[11px] text-slate-500 font-mono">
                          {dateText}
                        </span>
                      )}
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      );
    };

    const renderIndicatorTable = (title: string, date: string, indicators: IndicatorSeries[]) => (
      <div className="bg-slate-900/60 border border-slate-800 rounded-lg overflow-hidden shadow-lg backdrop-blur">
        <div className="px-4 py-3 bg-slate-900/80 border-b border-slate-800 flex justify-between items-center">
          <h2 className="text-base font-bold text-white">{title}</h2>
          <span className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono">
            {date || 'N/A'}
          </span>
        </div>
        <div className="overflow-x-auto">
          {indicators.length === 0 ? (
            <div className="p-6 text-center text-slate-500 text-sm italic">
              No indicators available for this timeframe.
            </div>
          ) : (
            <table className="w-full text-left border-collapse text-sm">
              <thead>
                <tr className="bg-slate-950 text-slate-400 font-bold border-b border-slate-800">
                  <th className="p-4 w-1/3">Indicator</th>
                  <th className="p-4 w-2/3">Values</th>
                </tr>
              </thead>
              <tbody>
                {indicators.map((ind, idx) => {
                  const pt = ind.points.length > 0 ? ind.points[0] : null;
                  return (
                    <tr key={`${ind.type}-${ind.params}-${idx}`} className="border-b border-slate-800/40 hover:bg-slate-900/20 transition-colors">
                      <td className="p-4 font-bold text-slate-300">
                        {formatLabel(ind.label || `${ind.type} (${ind.params})`)}
                      </td>
                      <td className="p-4 text-slate-400 font-mono">
                        {pt ? (
                          <div className="flex flex-wrap gap-4">
                            {Object.entries(pt.values).map(([k, v]) => (
                              <div key={k} className="flex gap-2 items-center">
                                <span className="text-[10px] text-slate-500 uppercase tracking-wider">{k}:</span>
                                <span className="text-slate-200">
                                  {Number(v).toLocaleString(undefined, { maximumFractionDigits: 4 })}
                                </span>
                              </div>
                            ))}
                          </div>
                        ) : (
                          <span className="text-slate-600 italic">No data</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          )}
        </div>
      </div>
    );

    const dailyDate = dailyIndicators[0]?.points[0]?.date || candle.date;
    const weeklyDate = weeklyIndicators[0]?.points[0]?.date || '';

    return (
      <div className="flex-1 overflow-y-auto p-4 space-y-4 bg-slate-950 text-slate-200">
        {/* Summary Banner */}
        <PriceSummaryBanner
          ltp={candle.close}
          change={priceChange}
          changePct={priceChangePct}
          changeSubtitle={priceChangeSubtitle}
          open={candle.open}
          high={candle.high}
          low={candle.low}
          close={candle.close}
          volume={candle.vol}
          date={formatSectionDate(candle.date)}
          tradeDecision={latestTradeDecision}
          tradeDecisionLoading={tradeDecisionLoading}
          tradeDecisionError={tradeDecisionError}
        />

        {/* Support and Resistance Section */}
        {filteredSupportResistances.length > 0 && (
          <div className="bg-slate-900/60 border border-slate-800 rounded-lg p-4 shadow-lg backdrop-blur">
            <div className="flex justify-between items-center mb-4">
              <h2 className="text-base font-bold text-white">Support & Resistance Zones</h2>
              <span className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono">
                {formatSectionDate(candle.date)}
              </span>
            </div>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-sm">
              <div>
                <span className="text-emerald-500/80 block text-xs uppercase tracking-wider mb-2 font-bold">Support Zones</span>
                <div className="space-y-1">
                  {filteredSupportResistances.filter(sr => sr.levelType === 'SUPPORT').map((sr, idx) => (
                    <div key={idx} className="flex justify-between items-center text-slate-300 font-mono bg-emerald-950/20 px-3 py-1.5 rounded border border-emerald-900/30">
                      <span>{Number(sr.zoneBottom).toFixed(2)} - {Number(sr.zoneTop).toFixed(2)}</span>
                      <span className="text-xs text-slate-500">{sr.firstTouchDate ? `Since ${sr.firstTouchDate} · ` : ''}Touch: {sr.touchCount}</span>
                    </div>
                  ))}
                  {filteredSupportResistances.filter(sr => sr.levelType === 'SUPPORT').length === 0 && (
                    <div className="text-slate-600 italic text-xs py-1">No support zones found</div>
                  )}
                </div>
              </div>
              <div>
                <span className="text-rose-500/80 block text-xs uppercase tracking-wider mb-2 font-bold">Resistance Zones</span>
                <div className="space-y-1">
                  {filteredSupportResistances.filter(sr => sr.levelType === 'RESISTANCE').map((sr, idx) => (
                    <div key={idx} className="flex justify-between items-center text-slate-300 font-mono bg-rose-950/20 px-3 py-1.5 rounded border border-rose-900/30">
                      <span>{Number(sr.zoneBottom).toFixed(2)} - {Number(sr.zoneTop).toFixed(2)}</span>
                      <span className="text-xs text-slate-500">{sr.firstTouchDate ? `Since ${sr.firstTouchDate} · ` : ''}Touch: {sr.touchCount}</span>
                    </div>
                  ))}
                  {filteredSupportResistances.filter(sr => sr.levelType === 'RESISTANCE').length === 0 && (
                    <div className="text-slate-600 italic text-xs py-1">No resistance zones found</div>
                  )}
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Recent Candlestick Patterns */}
        {renderRecentPatterns(overviewPatterns, recentDailyCandles)}

        {/* Chart Patterns */}
        {renderChartPatterns(overviewChartPatterns, recentDailyCandles)}

        {/* Indicators Tables */}
        {renderIndicatorTable("Daily Indicators", formatSectionDate(dailyDate), dailyIndicators)}
        {renderIndicatorTable("Weekly Indicators", formatSectionDate(weeklyDate), weeklyIndicators)}
      </div>
    );
  };

  const renderContent = () => {
    if (!selectedTicker) {
      return (
        <div className="flex-1 flex items-center justify-center text-slate-500 italic">
          Select a ticker to view analysis
        </div>
      );
    }

    const latestChartCandle =
      chartCandleData.length > 0
        ? chartCandleData[chartCandleData.length - 1]
        : (analysisData?.candle ?? null);
    const priorChartCandle =
      chartCandleData.length > 1 ? chartCandleData[chartCandleData.length - 2] : null;

    const chartChangeBase = priorChartCandle
      ? priorChartCandle.close
      : (latestChartCandle ? latestChartCandle.open : null);
    const chartPriceChange =
      latestChartCandle && chartChangeBase !== null && chartChangeBase > 0
        ? latestChartCandle.close - chartChangeBase
        : null;
    const chartPriceChangePct =
      chartPriceChange !== null && chartChangeBase !== null && chartChangeBase > 0
        ? pctChange(chartPriceChange, chartChangeBase)
        : null;
    const chartPriceChangeSubtitle = priorChartCandle
      ? "(vs prev close)"
      : (latestChartCandle ? "(vs open)" : undefined);

    return (
      <>
        {/* Ticker Header & Tab bar */}
        <div className="p-4 border-b border-slate-800 flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            {/* Sidebar Toggle */}
            <button
              onClick={() => setSidebarOpen(!sidebarOpen)}
              className="p-1.5 rounded bg-slate-800 hover:bg-slate-700 text-slate-400 hover:text-white transition-colors"
              title={sidebarOpen ? "Collapse Left Menu" : "Expand Left Menu"}
            >
              {sidebarOpen ? (
                <ChevronLeft size={20} />
              ) : (
                <ChevronRight size={20} />
              )}
            </button>
            <div>
              <div className="flex items-center gap-2 flex-wrap">
                <h2 className="text-2xl font-bold text-white">
                  {selectedTicker}
                </h2>
                {selectedTickerObj?.isStale && (
                  <span
                    className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-xs font-semibold border border-amber-500/50 bg-amber-950/60 text-amber-300"
                    title="Corporate action or historical price change detected"
                    aria-label="Corporate action detected for selected ticker"
                  >
                    <AlertTriangle size={12} />
                    <span>Obsolete Data</span>
                  </span>
                )}
              </div>
              <p className="text-slate-400 text-sm">
                {selectedTickerName}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-3">
            {/* Tab Navigation */}
            <div className="flex bg-slate-900 border border-slate-800 p-0.5 rounded-lg">
              <button
                onClick={() => setActiveTab("overview")}
                className={`px-4 py-1.5 text-xs font-bold rounded-md transition-all ${
                  activeTab === "overview"
                    ? "bg-blue-600 text-white shadow-md"
                    : "text-slate-400 hover:text-slate-200"
                }`}
              >
                Technical Analysis
              </button>
              <button
                onClick={() => setActiveTab("charts")}
                className={`px-4 py-1.5 text-xs font-bold rounded-md transition-all ${
                  activeTab === "charts"
                    ? "bg-blue-600 text-white shadow-md"
                    : "text-slate-400 hover:text-slate-200"
                }`}
              >
                Technical Chart
              </button>
            </div>
          </div>

          <div className="flex items-center gap-4">
            {loading && <Loader2 className="animate-spin text-blue-500" />}
          </div>
        </div>

        {/* Dashboard Tab Content */}
        {activeTab === "overview" ? (
          renderOverview()
        ) : (
          <div className="flex-1 flex flex-col gap-4 p-4 overflow-hidden">
            {selectedTicker && (
              <PriceSummaryBanner
                ltp={latestChartCandle ? latestChartCandle.close : null}
                change={chartPriceChange}
                changePct={chartPriceChangePct}
                changeSubtitle={chartPriceChangeSubtitle}
                open={latestChartCandle ? latestChartCandle.open : null}
                high={latestChartCandle ? latestChartCandle.high : null}
                low={latestChartCandle ? latestChartCandle.low : null}
                close={latestChartCandle ? latestChartCandle.close : null}
                volume={latestChartCandle ? latestChartCandle.vol : null}
                date={
                  latestChartCandle?.date
                    ? formatSectionDate(latestChartCandle.date)
                    : null
                }
                tradeDecision={latestTradeDecision}
                tradeDecisionLoading={tradeDecisionLoading}
                tradeDecisionError={tradeDecisionError}
              />
            )}
            {selectedTicker && chartCandleData.length > 0 && (
              <div className="bg-slate-900/60 border border-slate-800 rounded-lg p-3 shadow-lg backdrop-blur flex flex-col gap-3">
                <div className="flex flex-col sm:flex-row sm:justify-between sm:items-center gap-3">
                  <IndicatorControls
                    configs={indicatorConfigs
                      .filter(
                        (c) =>
                          c.timeframe === timeframe &&
                          !(
                            c.type === "SMA" &&
                            c.source === "VOLUME" &&
                            c.params === "period=20"
                          ),
                      )
                      .sort((a, b) => {
                        const idxA = INDICATOR_ORDER.indexOf(a.label);
                        const idxB = INDICATOR_ORDER.indexOf(b.label);
                        if (idxA === -1 && idxB === -1) return a.label.localeCompare(b.label);
                        if (idxA === -1) return 1;
                        if (idxB === -1) return -1;
                        return idxA - idxB;
                      })}
                    enabled={enabledIndicators}
                    onToggle={toggleIndicator}
                  >
                    <button
                      onClick={() => setShowCandlestickPatterns(!showCandlestickPatterns)}
                      aria-pressed={showCandlestickPatterns}
                      className={`px-2.5 py-1 text-xs font-semibold rounded-md border transition-colors ${
                        showCandlestickPatterns
                          ? 'bg-blue-600 border-blue-500 text-white'
                          : 'bg-slate-900 border-slate-700 text-slate-400 hover:text-slate-200 hover:border-slate-600'
                      }`}
                    >
                      CSP
                    </button>
                    <button
                      onClick={() => setShowSupportResistance(!showSupportResistance)}
                      aria-pressed={showSupportResistance}
                      className={`px-2.5 py-1 text-xs font-semibold rounded-md border transition-colors ${
                        showSupportResistance
                          ? 'bg-blue-600 border-blue-500 text-white'
                          : 'bg-slate-900 border-slate-700 text-slate-400 hover:text-slate-200 hover:border-slate-600'
                      }`}
                    >
                      S/R
                    </button>
                    <button
                      onClick={() => setShowChartPatterns(!showChartPatterns)}
                      aria-pressed={showChartPatterns}
                      className={`px-2.5 py-1 text-xs font-semibold rounded-md border transition-colors ${
                        showChartPatterns
                          ? 'bg-blue-600 border-blue-500 text-white'
                          : 'bg-slate-900 border-slate-700 text-slate-400 hover:text-slate-200 hover:border-slate-600'
                      }`}
                    >
                      CP
                    </button>
                  </IndicatorControls>
                  <div className="flex bg-slate-950 border border-slate-800 p-0.5 rounded-lg self-start sm:self-auto">
                    <button
                      onClick={() => setTimeframe("DAILY")}
                      className={`px-3 py-1.5 text-xs font-bold rounded-md transition-all ${
                        timeframe === "DAILY"
                          ? "bg-blue-600 text-white shadow-sm"
                          : "text-slate-400 hover:text-slate-200"
                      }`}
                    >
                      Daily
                    </button>
                    <button
                      onClick={() => setTimeframe("WEEKLY")}
                      className={`px-3 py-1.5 text-xs font-bold rounded-md transition-all ${
                        timeframe === "WEEKLY"
                          ? "bg-blue-600 text-white shadow-sm"
                          : "text-slate-400 hover:text-slate-200"
                      }`}
                    >
                      Weekly
                    </button>
                  </div>
                </div>
              </div>
            )}
            <div className="flex-1 relative min-h-0 bg-slate-950 border border-slate-800 rounded-lg overflow-hidden">
              {chartCandleData.length > 0 && loadedSymbol ? (
                <ErrorBoundary>
                  <Chart
                    data={chartCandleData}
                    indicators={chartIndicators}
                    enabled={enabledIndicators}
                    configs={indicatorConfigs}
                    symbol={loadedSymbol}
                    timeframe={loadedTimeframe}
                    candlestickPatterns={candlestickPatterns}
                    showCandlestickPatterns={showCandlestickPatterns}
                    supportResistances={filteredSupportResistances}
                    showSupportResistance={showSupportResistance}
                    chartPatterns={chartPatterns}
                    showChartPatterns={showChartPatterns}
                    onLoadOlderData={handleLoadOlderData}
                  />
                </ErrorBoundary>
              ) : (
                <div className="absolute inset-0 flex flex-col items-center justify-center text-slate-500 gap-3 p-8">
                  {loading ? (
                    <>
                      <Loader2 className="animate-spin text-blue-500" size={32} />
                      <p className="text-sm font-semibold text-slate-400">Loading chart data...</p>
                    </>
                  ) : (
                    <div className="bg-amber-900/20 border border-amber-500/30 rounded-xl p-6 max-w-md w-full text-center">
                      <AlertCircle className="text-amber-500 mx-auto mb-4" size={48} />
                      <h3 className="text-lg font-bold text-white">Daily & Weekly Price Data Unavailable</h3>
                      <p className="text-amber-200/70 mt-2 text-sm leading-relaxed">
                        Daily and weekly price data is not available for{" "}
                        <span className="font-mono text-blue-400 font-semibold">{selectedTicker}</span>
                        {selectedTickerName && selectedTickerName !== selectedTicker ? ` (${selectedTickerName})` : ""}.
                      </p>
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>
        )}
      </>
    );
  };

  return (
    <div className="flex flex-col h-screen bg-slate-900 overflow-hidden">
      <Header
        staleTickersCount={staleTickers.length}
        onOpenStaleModal={() => setIsStaleModalOpen(true)}
      />
      <div className="flex flex-1 overflow-hidden">
        {sidebarOpen && (
          <Sidebar
            tickers={tickers}
            selectedTicker={selectedTicker}
            onSelectTicker={setSelectedTicker}
          />
        )}
        <main className="flex-1 flex flex-col bg-slate-950 overflow-hidden">
          {renderContent()}
        </main>
      </div>
      <CandlestickPatternModal
        isOpen={isCspModalOpen}
        onClose={() => setIsCspModalOpen(false)}
        initialPatternId={selectedPatternId}
      />
      <ChartPatternModal
        isOpen={isCpModalOpen}
        onClose={() => setIsCpModalOpen(false)}
        initialPatternId={selectedCpId}
      />
      <StaleTickersModal
        isOpen={isStaleModalOpen}
        staleTickers={staleTickers}
        onClose={() => setIsStaleModalOpen(false)}
        onDeleteTickerData={handleDeleteTickerData}
      />
    </div>
  );
}

export default App;
