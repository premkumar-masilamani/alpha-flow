import { describe, it, expect, vi, beforeEach } from 'vitest';
import axios from 'axios';
import {
    getTickers,
    getCandleData,
    deleteTickerData,
    getIndicatorConfigs,
    getIndicatorSeries,
    getTechnicalAnalysis,
    getCandlestickPatterns,
    getSupportResistances,
    getChartPatterns,
    getLatestTradeDecision,
    getTradeDecisions,
    invalidateTradeDecisionCache,
    clearApiCaches,
    indicatorKey,
    type Ticker,
    type DailyCandleData,
    type IndicatorConfig,
    type IndicatorSeries,
    type LatestTradeDecision
} from './api';

// Mock axios completely
vi.mock('axios');
const mockedAxios = vi.mocked(axios, true);

describe('API Service Layer Tests', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        clearApiCaches();
    });

    describe('getTickers', () => {
        it('should successfully fetch list of active tickers', async () => {
            const mockTickers: Ticker[] = [
                { id: 1, symbol: 'BTC-USD', name: 'Bitcoin USD' },
                { id: 2, symbol: 'AAPL', name: 'Apple Inc.' }
            ];

            mockedAxios.get.mockResolvedValueOnce({ data: mockTickers });

            const result = await getTickers();
            expect(result).toEqual(mockTickers);
            expect(mockedAxios.get).toHaveBeenCalledWith(expect.stringContaining('/tickers'));
        });
    });

    describe('getCandleData', () => {
        it('should fetch and cache daily candle data', async () => {
            const mockCandles: DailyCandleData[] = [
                { date: '2026-06-01', open: 100, high: 110, low: 90, close: 105, vol: 5000 }
            ];

            mockedAxios.get.mockResolvedValueOnce({ data: mockCandles });

            // First call - should trigger network request
            const result1 = await getCandleData('AAPL', 'DAILY', 0);
            expect(result1).toEqual(mockCandles);
            expect(mockedAxios.get).toHaveBeenCalledTimes(1);

            // Second call - should serve from cache
            const result2 = await getCandleData('AAPL', 'DAILY', 0);
            expect(result2).toEqual(mockCandles);
            expect(mockedAxios.get).toHaveBeenCalledTimes(1); // Call count should still be 1
        });

        it('should request weekly data endpoint when timeframe is WEEKLY', async () => {
            const mockCandles: DailyCandleData[] = [];
            mockedAxios.get.mockResolvedValueOnce({ data: mockCandles });

            await getCandleData('BTC-USD', 'WEEKLY', 0);
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/BTC-USD/prices'),
                expect.objectContaining({ params: expect.objectContaining({ timeframe: 'weekly' }) })
            );
        });
    });

    describe('getIndicatorConfigs', () => {
        it('should fetch list of active indicator configurations', async () => {
            const mockConfigs: IndicatorConfig[] = [
                { timeframe: 'DAILY', type: 'SMA', source: 'CLOSE', params: 'period=10', label: 'SMA(10)' }
            ];

            mockedAxios.get.mockResolvedValueOnce({ data: mockConfigs });

            const result = await getIndicatorConfigs();
            expect(result).toEqual(mockConfigs);
            expect(mockedAxios.get).toHaveBeenCalledWith(expect.stringContaining('/indicator-definitions'));
        });
    });

    describe('getIndicatorSeries', () => {
        it('should fetch and cache indicator series data', async () => {
            const mockSeries: IndicatorSeries[] = [
                {
                    type: 'RSI',
                    source: 'CLOSE',
                    params: 'period=14',
                    label: 'RSI(14)',
                    points: [{ date: '2026-06-01', values: { value: 50 } }]
                }
            ];

            mockedAxios.get.mockResolvedValueOnce({ data: mockSeries });

            const result1 = await getIndicatorSeries('AAPL', 'DAILY', 0);
            expect(result1).toEqual(mockSeries);
            expect(mockedAxios.get).toHaveBeenCalledTimes(1);

            // Call again, should load from cache
            const result2 = await getIndicatorSeries('AAPL', 'DAILY', 0);
            expect(result2).toEqual(mockSeries);
            expect(mockedAxios.get).toHaveBeenCalledTimes(1);
        });
    });

    describe('getTechnicalAnalysis', () => {
        it('should fetch today snapshot aggregating candles and indicators', async () => {
            const mockCandles = [{ date: '2026-06-01', open: 100, high: 110, low: 90, close: 105, vol: 5000 }];
            const mockDaily = [{ type: 'RSI', source: 'CLOSE', params: 'period=14', label: 'RSI', points: [{ date: '2026-06-01', values: { value: 50 } }] }];
            const mockWeekly = [{ type: 'MACD', source: 'CLOSE', params: 'fast=12', label: 'MACD', points: [{ date: '2026-05-31', values: { value: 1 } }] }];
            
            // Promise.all calls getCandleData, getIndicatorSeries(DAILY), getIndicatorSeries(WEEKLY).
            // But getCandleData and getIndicatorSeries are mocked? No, we are testing the API service which CALLS axios.
            // Let's mock the axios responses in order or by URL.
            mockedAxios.get.mockImplementation((url, config: unknown) => {
                const params = (config as { params?: { timeframe?: string } })?.params;
                if (url.includes('/prices')) return Promise.resolve({ data: mockCandles });
                if (url.includes('/indicators') && params?.timeframe === 'daily') return Promise.resolve({ data: mockDaily });
                if (url.includes('/indicators') && params?.timeframe === 'weekly') return Promise.resolve({ data: mockWeekly });
                return Promise.resolve({ data: [] });
            });

            const result = await getTechnicalAnalysis('AAPL');
            expect(result).toEqual({
                symbol: 'AAPL',
                candle: mockCandles[0],
                dailyIndicators: mockDaily,
                weeklyIndicators: mockWeekly,
            });
            expect(mockedAxios.get).toHaveBeenCalledTimes(3);
        });
    });

    describe('indicatorKey utility', () => {
        it('should generate stable identifier string from configs', () => {
            const config = { type: 'EMA', source: 'CLOSE', params: 'period=50' };
            expect(indicatorKey(config)).toBe('EMA|CLOSE|period=50');
        });
    });

    describe('getSupportResistances', () => {
        it('should fetch support resistances with query parameters', async () => {
            mockedAxios.get.mockResolvedValueOnce({ data: [] });
            await getSupportResistances('AAPL', 'DAILY', '2026-06-01');
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/AAPL/support-resistances'),
                { params: { timeframe: 'daily', date: '2026-06-01' } }
            );
        });

        it('should fetch weekly support resistances with query parameters', async () => {
            mockedAxios.get.mockResolvedValueOnce({ data: [] });
            await getSupportResistances('AAPL', 'WEEKLY', '2026-06-01');
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/AAPL/support-resistances'),
                { params: { timeframe: 'weekly', date: '2026-06-01' } }
            );
        });

        it('should return support resistances with touch dates', async () => {
            const mockData = [
                {
                    priceDate: '2026-06-01',
                    firstTouchDate: '2026-01-15',
                    lastTouchDate: '2026-05-20',
                    zoneBottom: 100,
                    zoneTop: 105,
                    zoneMidpoint: 102.5,
                    levelType: 'SUPPORT' as const,
                    touchCount: 3,
                }
            ];
            mockedAxios.get.mockResolvedValueOnce({ data: mockData });
            const result = await getSupportResistances('AAPL', 'DAILY', '2026-06-01');
            expect(result).toEqual(mockData);
        });

        it('should normalize ISO OffsetDateTime date string to YYYY-MM-DD', async () => {
            mockedAxios.get.mockResolvedValueOnce({ data: [] });
            await getSupportResistances('TSLA', 'DAILY', '2026-10-12T00:00:00-04:00');
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/TSLA/support-resistances'),
                { params: { timeframe: 'daily', date: '2026-10-12' } }
            );
        });
    });

    describe('getChartPatterns', () => {
        it('should fetch chart patterns with required date and default parameters', async () => {
            const mockPatterns = [
                {
                    id: 1,
                    priceDate: '2026-06-01',
                    patternType: 'DOUBLE_TOP',
                    shortName: 'DT',
                    displayName: 'Double Top',
                    sentiment: 'BEARISH_REVERSAL',
                    status: 'COMPLETED',
                    startDate: '2026-01-01',
                    endDate: '2026-01-10',
                    pivotPoints: []
                }
            ];
            mockedAxios.get.mockResolvedValueOnce({ data: mockPatterns });

            const result = await getChartPatterns('AAPL', 'DAILY', '2026-06-01');
            expect(result).toEqual(mockPatterns);
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/AAPL/chart-patterns'),
                { params: { timeframe: 'daily', date: '2026-06-01', page: 0 } }
            );
        });

        it('should fetch chart patterns with explicit status and weekly timeframe', async () => {
            mockedAxios.get.mockResolvedValueOnce({ data: [] });

            await getChartPatterns('AAPL', 'WEEKLY', '2026-06-01T00:00:00Z', 'IN_PROGRESS', 1);
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/AAPL/chart-patterns'),
                { params: { timeframe: 'weekly', date: '2026-06-01', page: 1, statuses: 'IN_PROGRESS' } }
            );
        });

        it('should fetch chart patterns with array of statuses', async () => {
            mockedAxios.get.mockResolvedValueOnce({ data: [] });

            await getChartPatterns('AAPL', 'DAILY', '2026-06-01', ['IN_PROGRESS', 'COMPLETED'], 0);
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/AAPL/chart-patterns'),
                { params: { timeframe: 'daily', date: '2026-06-01', page: 0, statuses: 'IN_PROGRESS,COMPLETED' } }
            );
        });
    });

    describe('deleteTickerData', () => {
        it('should call DELETE endpoint and invalidate cached candles for that symbol', async () => {
            const cachedCandles: DailyCandleData[] = [
                { date: '2026-06-01', open: 100, high: 105, low: 99, close: 102, vol: 1000 }
            ];
            mockedAxios.get.mockResolvedValueOnce({ data: cachedCandles });
            await getCandleData('CACHE_TEST', 'DAILY', 0, 250);
            expect(mockedAxios.get).toHaveBeenCalledTimes(1);

            mockedAxios.delete.mockResolvedValueOnce({ status: 200 });

            await deleteTickerData('CACHE_TEST');
            expect(mockedAxios.delete).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/CACHE_TEST/data')
            );

            // Cache should be evicted so subsequent fetch hits network again
            mockedAxios.get.mockResolvedValueOnce({ data: [] });
            const freshCandles = await getCandleData('CACHE_TEST', 'DAILY', 0, 250);
            expect(freshCandles).toEqual([]);
            expect(mockedAxios.get).toHaveBeenCalledTimes(2);
        });
    });

    describe('trade decisions API', () => {
        it('should fetch and cache latest trade decision and invalidate on deleteTickerData', async () => {
            const payload: LatestTradeDecision = {
                date: '2026-11-28',
                decision: 'BUY',
                rules: [
                    { ruleName: 'WEEKLY_MACD', action: 'BUY', condition: 'UPTICK' },
                ],
            };
            invalidateTradeDecisionCache('TD_CACHE');
            mockedAxios.get.mockResolvedValueOnce({ status: 200, data: [payload] });

            const first = await getLatestTradeDecision('TD_CACHE');
            expect(first).toEqual(payload);
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/TD_CACHE/trade-decisions'),
                { params: { page: 0, size: 1 } }
            );
            const second = await getLatestTradeDecision('TD_CACHE');
            expect(second).toEqual(payload);
            expect(mockedAxios.get).toHaveBeenCalledTimes(1);

            mockedAxios.delete.mockResolvedValueOnce({ status: 200 });
            await deleteTickerData('TD_CACHE');

            mockedAxios.get.mockResolvedValueOnce({ status: 200, data: [] });
            const afterReset = await getLatestTradeDecision('TD_CACHE');
            expect(afterReset).toBeNull();
            expect(mockedAxios.get).toHaveBeenCalledTimes(2);
        });

        it('should fetch paginated trade decisions history', async () => {
            const history = [{ date: '2026-11-28', decision: 'HOLD', rules: [] }];
            mockedAxios.get.mockResolvedValueOnce({ data: history });

            const result = await getTradeDecisions('AAPL', 0, 50);
            expect(result).toEqual(history);
            expect(mockedAxios.get).toHaveBeenCalledWith(
                expect.stringContaining('/tickers/AAPL/trade-decisions'),
                { params: { page: 0, size: 50 } }
            );
        });

        it('should cache candlestick patterns, support resistances, and chart patterns and keep same-day data fresh beyond 1 hour', async () => {
            vi.useFakeTimers();
            vi.setSystemTime(new Date('2026-12-06T10:00:00Z'));

            mockedAxios.get.mockResolvedValueOnce({ data: [{ date: '2026-12-06', shortName: 'H', longName: 'Hammer', sentiment: 'BULLISH_REVERSAL' }] });
            mockedAxios.get.mockResolvedValueOnce({ data: [] });
            mockedAxios.get.mockResolvedValueOnce({ data: [] });

            await getCandlestickPatterns('META', 'DAILY', 0);
            await getSupportResistances('META', 'DAILY', '2026-12-06');
            await getChartPatterns('META', 'DAILY', '2026-12-06');
            expect(mockedAxios.get).toHaveBeenCalledTimes(3);

            // Advance 3 hours on the same calendar day — same-day data stays fresh without re-fetching
            vi.advanceTimersByTime(3 * 60 * 60 * 1000);
            await getCandlestickPatterns('META', 'DAILY', 0);
            await getSupportResistances('META', 'DAILY', '2026-12-06');
            await getChartPatterns('META', 'DAILY', '2026-12-06');
            expect(mockedAxios.get).toHaveBeenCalledTimes(3);

            // Advance to next calendar day — cache expires and re-fetches
            vi.setSystemTime(new Date('2026-12-07T10:00:00Z'));
            mockedAxios.get.mockResolvedValueOnce({ data: [] });
            await getSupportResistances('META', 'DAILY', '2026-12-06');
            expect(mockedAxios.get).toHaveBeenCalledTimes(4);

            vi.useRealTimers();
        });
    });
});

