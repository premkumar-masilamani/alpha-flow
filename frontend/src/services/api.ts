import axios from 'axios';

const API_BASE_URL = `${import.meta.env.NEXT_PUBLIC_API_URL || ''}/api`;

export const CHART_WINDOW = 250;

// The backend re-syncs prices hourly; also treat data whose latest date matches today as fresh
// for the rest of the calendar day while strictly capping cache size for 500+ tickers.
const CACHE_DURATION = 60 * 60 * 1000; // 1 hour
const MAX_CACHE_ENTRIES = 50;

const getTodayIsoDate = (): string => {
    const now = new Date();
    const year = now.getFullYear();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
};

const normalizeIsoDate = (date?: string | null): string | null => {
    if (!date) return null;
    return date.length >= 10 ? date.substring(0, 10) : date;
};

interface CacheEntry<T> {
    data: T;
    timestamp: number;
    dataDate: string | null;
}

class BoundedLruCache<T> {
    private readonly store = new Map<string, CacheEntry<T>>();
    private readonly maxEntries: number;
    private readonly ttlMs: number;

    constructor(maxEntries = MAX_CACHE_ENTRIES, ttlMs = CACHE_DURATION) {
        this.maxEntries = maxEntries;
        this.ttlMs = ttlMs;
    }

    get(key: string): T | undefined {
        const entry = this.store.get(key);
        if (!entry) return undefined;

        const now = Date.now();
        const withinTtl = now - entry.timestamp < this.ttlMs;
        const isTodayData = entry.dataDate !== null && entry.dataDate === getTodayIsoDate();

        if (!withinTtl && !isTodayData) {
            this.store.delete(key);
            return undefined;
        }

        // Refresh LRU recency
        this.store.delete(key);
        this.store.set(key, entry);
        return entry.data;
    }

    set(key: string, data: T, dataDate?: string | null): void {
        this.store.delete(key);
        this.store.set(key, {
            data,
            timestamp: Date.now(),
            dataDate: normalizeIsoDate(dataDate),
        });

        while (this.store.size > this.maxEntries) {
            const oldestKey = this.store.keys().next().value;
            if (oldestKey === undefined) break;
            this.store.delete(oldestKey);
        }
    }

    delete(key: string): void {
        this.store.delete(key);
    }

    deleteByPrefix(prefix: string): void {
        for (const key of Array.from(this.store.keys())) {
            if (key.startsWith(prefix)) {
                this.store.delete(key);
            }
        }
    }

    clear(): void {
        this.store.clear();
    }
}

export type TickerType = 'STOCK' | 'INDEX';
export type Country = 'US' | 'IN';

export interface Ticker {
    id: number;
    symbol: string;
    name: string;
    type?: TickerType;
    country?: Country;
    isStale?: boolean;
    tradeDecision?: TradeAction | null;
}

export interface DailyCandleData {
    date: string;
    open: number;
    high: number;
    low: number;
    close: number;
    vol: number;
}

export const getTickers = async (): Promise<Ticker[]> => {
    const response = await axios.get(`${API_BASE_URL}/tickers`);
    return response.data;
};

const candleDataCache = new BoundedLruCache<DailyCandleData[]>();
const indicatorCache = new BoundedLruCache<IndicatorSeries[]>();
const candlestickPatternCache = new BoundedLruCache<CandlestickPatternData[]>();
const supportResistanceCache = new BoundedLruCache<SupportResistanceData[]>();
const chartPatternCache = new BoundedLruCache<ChartPatternData[]>();
const latestTradeDecisionCache = new BoundedLruCache<LatestTradeDecision | null>();

export const invalidateCandleCache = (symbol: string): void => {
    candleDataCache.deleteByPrefix(`${symbol}:`);
};

export const invalidateTradeDecisionCache = (symbol: string): void => {
    latestTradeDecisionCache.delete(symbol);
};

export const invalidateTickerCaches = (symbol: string): void => {
    const prefix = `${symbol}:`;
    candleDataCache.deleteByPrefix(prefix);
    indicatorCache.deleteByPrefix(prefix);
    candlestickPatternCache.deleteByPrefix(prefix);
    supportResistanceCache.deleteByPrefix(prefix);
    chartPatternCache.deleteByPrefix(prefix);
    latestTradeDecisionCache.delete(symbol);
};

export const clearApiCaches = (): void => {
    candleDataCache.clear();
    indicatorCache.clear();
    candlestickPatternCache.clear();
    supportResistanceCache.clear();
    chartPatternCache.clear();
    latestTradeDecisionCache.clear();
};

export const deleteTickerData = async (symbol: string): Promise<void> => {
    await axios.delete(`${API_BASE_URL}/tickers/${encodeURIComponent(symbol)}/data`);
    invalidateTickerCaches(symbol);
};

export type Timeframe = 'DAILY' | 'WEEKLY';

export const getCandleData = async (
    symbol: string,
    timeframe: Timeframe = 'DAILY',
    page: number = 0,
    size: number = CHART_WINDOW,
    forceFresh = false
): Promise<DailyCandleData[]> => {
    const cacheKey = `${symbol}:${timeframe}:${page}:${size ?? 'default'}`;
    if (!forceFresh) {
        const cached = candleDataCache.get(cacheKey);
        if (cached !== undefined) return cached;
    }

    const url = `${API_BASE_URL}/tickers/${symbol}/prices`;
    const params: Record<string, string | number> = { timeframe: timeframe.toLowerCase(), page, size };
    const response = await axios.get<DailyCandleData[]>(url, { params });
    const latestDate = response.data.length > 0 ? response.data[response.data.length - 1].date : null;
    candleDataCache.set(cacheKey, response.data, latestDate);

    return response.data;
};

// One configured (indicator, source, params) combo from the discovery endpoint.
export interface IndicatorConfig {
    timeframe: Timeframe;
    type: string;
    source: string;
    params: string;
    label: string;
}

// One bar's reading; `values` is keyed by output name (e.g. MACD -> macd/signal/histogram).
export interface IndicatorPoint {
    date: string;
    values: Record<string, number>;
}

export interface IndicatorSeries {
    type: string;
    source: string;
    params: string;
    label: string;
    points: IndicatorPoint[];
}

// Stable key identifying a combo across the config and series endpoints.
export const indicatorKey = (i: {type: string; source: string; params: string}): string =>
    `${i.type}|${i.source}|${i.params}`;

export const getIndicatorConfigs = async (): Promise<IndicatorConfig[]> => {
    const response = await axios.get(`${API_BASE_URL}/indicator-definitions`);
    return response.data;
};

export const getIndicatorSeries = async (
    symbol: string,
    timeframe: Timeframe,
    page: number = 0,
    size: number = CHART_WINDOW
): Promise<IndicatorSeries[]> => {
    const cacheKey = `${symbol}:${timeframe}:${page}:${size ?? 'default'}`;
    const cached = indicatorCache.get(cacheKey);
    if (cached !== undefined) return cached;

    const response = await axios.get<IndicatorSeries[]>(`${API_BASE_URL}/tickers/${symbol}/indicators`, {
        params: { timeframe: timeframe.toLowerCase(), page, size }
    });
    const latestPointDate = response.data.reduce<string | null>((latest, series) => {
        if (series.points.length === 0) return latest;
        const pointDate = normalizeIsoDate(series.points[series.points.length - 1].date);
        if (!pointDate) return latest;
        return !latest || pointDate > latest ? pointDate : latest;
    }, null);
    indicatorCache.set(cacheKey, response.data, latestPointDate);

    return response.data;
};

export interface TechnicalAnalysisData {
    symbol: string;
    candle: DailyCandleData | null;
    dailyIndicators: IndicatorSeries[];
    weeklyIndicators: IndicatorSeries[];
}

export const getTechnicalAnalysis = async (symbol: string): Promise<TechnicalAnalysisData> => {
    const [candles, dailyInds, weeklyInds] = await Promise.all([
        getCandleData(symbol, 'DAILY', 0, 1),
        getIndicatorSeries(symbol, 'DAILY', 0, 1),
        getIndicatorSeries(symbol, 'WEEKLY', 0, 1)
    ]);

    return {
        symbol,
        candle: candles.length > 0 ? candles[0] : null,
        dailyIndicators: dailyInds,
        weeklyIndicators: weeklyInds
    };
};

export const SENTIMENT_TYPES = {
    BULLISH_REVERSAL: 'BULLISH_REVERSAL',
    BEARISH_REVERSAL: 'BEARISH_REVERSAL',
    BULLISH_CONTINUATION: 'BULLISH_CONTINUATION',
    BEARISH_CONTINUATION: 'BEARISH_CONTINUATION',
} as const;

export type SentimentType = typeof SENTIMENT_TYPES[keyof typeof SENTIMENT_TYPES];

export interface CandlestickPatternData {
    date: string;
    shortName: string;
    longName: string;
    sentiment: SentimentType;
}

export const getCandlestickPatterns = async (
    symbol: string,
    timeframe: Timeframe = 'DAILY',
    page: number = 0
): Promise<CandlestickPatternData[]> => {
    const cacheKey = `${symbol}:${timeframe}:${page}`;
    const cached = candlestickPatternCache.get(cacheKey);
    if (cached !== undefined) return cached;

    const url = `${API_BASE_URL}/tickers/${symbol}/candlestick-patterns`;
    const response = await axios.get<CandlestickPatternData[]>(url, {
        params: { timeframe: timeframe.toLowerCase(), page }
    });
    const latestDate = response.data.length > 0 ? response.data[0].date : null;
    candlestickPatternCache.set(cacheKey, response.data, latestDate);
    return response.data;
};

export const LEVEL_TYPES = {
    SUPPORT: 'SUPPORT',
    RESISTANCE: 'RESISTANCE',
} as const;

export type LevelType = typeof LEVEL_TYPES[keyof typeof LEVEL_TYPES];

export interface SupportResistanceData {
    priceDate: string;
    firstTouchDate?: string;
    lastTouchDate?: string;
    zoneBottom: number;
    zoneTop: number;
    zoneMidpoint: number;
    levelType: LevelType;
    touchCount: number;
}

export const getSupportResistances = async (
    symbol: string,
    timeframe: Timeframe = 'DAILY',
    date: string
): Promise<SupportResistanceData[]> => {
    const normalizedDate = date.length >= 10 ? date.substring(0, 10) : date;
    const cacheKey = `${symbol}:${timeframe}:${normalizedDate}`;
    const cached = supportResistanceCache.get(cacheKey);
    if (cached !== undefined) return cached;

    const url = `${API_BASE_URL}/tickers/${symbol}/support-resistances`;
    const response = await axios.get<SupportResistanceData[]>(url, {
        params: { timeframe: timeframe.toLowerCase(), date: normalizedDate }
    });
    supportResistanceCache.set(cacheKey, response.data, normalizedDate);
    return response.data;
};

export const CHART_PATTERN_STATUSES = {
    IN_PROGRESS: 'IN_PROGRESS',
    COMPLETED: 'COMPLETED',
    TARGET_REACHED: 'TARGET_REACHED',
    INVALIDATED: 'INVALIDATED',
} as const;

export type ChartPatternStatus = typeof CHART_PATTERN_STATUSES[keyof typeof CHART_PATTERN_STATUSES];

export interface ChartPatternPivotData {
    date: string;
    price: number;
    type: 'HIGH' | 'LOW';
    role: string;
}

export interface ChartPatternData {
    id: number;
    priceDate: string;
    patternType: string;
    shortName: string;
    displayName: string;
    sentiment: SentimentType;
    status: ChartPatternStatus;
    startDate: string;
    endDate: string;
    breakoutDate?: string | null;
    necklineSlope?: number | null;
    necklinePrice?: number | null;
    targetPrice?: number | null;
    stopLossPrice?: number | null;
    invalidationPrice?: number | null;
    pivotPoints: ChartPatternPivotData[];
}

export const getChartPatterns = async (
    symbol: string,
    timeframe: Timeframe = 'DAILY',
    date: string,
    statuses?: ChartPatternStatus | ChartPatternStatus[],
    page: number = 0
): Promise<ChartPatternData[]> => {
    const normalizedDate = date.length >= 10 ? date.substring(0, 10) : date;
    const statusesKey = statuses
        ? (Array.isArray(statuses) ? statuses.join(',') : statuses)
        : '';
    const cacheKey = `${symbol}:${timeframe}:${normalizedDate}:${statusesKey}:${page}`;
    const cached = chartPatternCache.get(cacheKey);
    if (cached !== undefined) return cached;

    const url = `${API_BASE_URL}/tickers/${symbol}/chart-patterns`;
    const params: Record<string, string | number> = {
        timeframe: timeframe.toLowerCase(),
        date: normalizedDate,
        page,
    };
    if (statuses) {
        params.statuses = statusesKey;
    }
    const response = await axios.get<ChartPatternData[]>(url, { params });
    chartPatternCache.set(cacheKey, response.data, normalizedDate);
    return response.data;
};

export type TradeAction = 'BUY' | 'SELL' | 'HOLD';

export interface TradeRuleVerdict {
    ruleName: string;
    action: TradeAction;
    condition: string | null;
    values?: Record<string, number>;
}

export interface LatestTradeDecision {
    date: string;
    decision: TradeAction;
    rules: TradeRuleVerdict[];
}

export interface TradeDecisionPoint {
    date: string;
    decision: TradeAction;
}

export const getLatestTradeDecision = async (
    symbol: string,
    forceFresh = false
): Promise<LatestTradeDecision | null> => {
    if (!forceFresh) {
        const cached = latestTradeDecisionCache.get(symbol);
        if (cached !== undefined) return cached;
    }

    const url = `${API_BASE_URL}/tickers/${encodeURIComponent(symbol)}/trade-decisions`;
    const response = await axios.get<LatestTradeDecision[]>(url, {
        params: { page: 0, size: 1 },
    });
    const data = Array.isArray(response.data) && response.data.length > 0
        ? response.data[0]
        : null;
    latestTradeDecisionCache.set(symbol, data, data?.date ?? null);

    return data;
};

export const getTradeDecisions = async (
    symbol: string,
    page: number = 0,
    size: number = CHART_WINDOW
): Promise<TradeDecisionPoint[]> => {
    const url = `${API_BASE_URL}/tickers/${encodeURIComponent(symbol)}/trade-decisions`;
    const response = await axios.get<TradeDecisionPoint[]>(url, {
        params: { page, size },
    });
    return response.data;
};
