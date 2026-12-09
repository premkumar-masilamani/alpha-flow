import { render, screen, within } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import TradeDecisionCard from './TradeDecisionCard';
import TradeDecisionBadge from './TradeDecisionBadge';

describe('TradeDecisionBadge Component', () => {
    it('renders prominent BUY/SELL/HOLD buttons with active state and risk conviction pill', () => {
        const { rerender } = render(
            <TradeDecisionBadge
                decision={{
                    date: '2026-11-30',
                    decision: 'BUY',
                    conviction: 'HIGH',
                    rules: [],
                }}
            />
        );

        expect(screen.getByTestId('trade-decision-btn-buy')).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByTestId('trade-decision-btn-sell')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByTestId('trade-decision-btn-hold')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.queryByTestId('trade-decision-conviction')).not.toBeInTheDocument();

        rerender(
            <TradeDecisionBadge
                decision={{
                    date: '2026-11-30',
                    decision: 'BUY',
                    conviction: 'CAUTIOUS',
                    rules: [],
                }}
            />
        );
        expect(screen.getByTestId('trade-decision-conviction')).toHaveTextContent('Caution');
    });

    it('renders loading, empty, and error states gracefully', () => {
        const { rerender } = render(<TradeDecisionBadge decision={null} loading={true} />);
        expect(screen.getByText('Loading decision...')).toBeInTheDocument();

        rerender(<TradeDecisionBadge decision={null} loading={false} />);
        expect(screen.getByText('No Signal')).toBeInTheDocument();

        rerender(<TradeDecisionBadge decision={null} error="unavailable" />);
        expect(screen.getByText('Decision unavailable')).toBeInTheDocument();
    });
});

describe('TradeDecisionCard Component', () => {
    it('splits momentum rules on the left (with Previous) and EMA/Volume on the right (without Previous, with Price sorted among EMAs)', () => {
        render(
            <TradeDecisionCard
                currentPrice={107.25}
                decision={{
                    date: '2026-11-30',
                    decision: 'BUY',
                    rules: [
                        {
                            ruleName: 'WEEKLY_MACD',
                            action: 'BUY',
                            condition: 'MACD_POSITIVE_CROSSOVER',
                            values: { macd: 12.34, signal: 10.12, prevMacd: 9.8, prevSignal: 10.0 },
                        },
                        {
                            ruleName: 'DAILY_STOCHASTIC',
                            action: 'BUY',
                            condition: 'STOCHASTIC_POSITIVE_CROSSOVER',
                            values: { k: 64.2, d: 58.1, prevK: 55.4, prevD: 57.2 },
                        },
                        {
                            ruleName: 'DAILY_RSI',
                            action: 'BUY',
                            condition: 'RSI_UPTICK',
                            values: { rsi: 61.45, prevRsi: 57.8 },
                        },
                        {
                            ruleName: 'DAILY_EMA',
                            action: 'BUY',
                            condition: 'EMA_POSITIVE_CROSSOVER',
                            values: {
                                emaFast: 110.5,
                                prevEmaFast: 108.2,
                                emaMedium: 105.1,
                                prevEmaMedium: 104.0,
                                emaSlow: 100.25,
                                prevEmaSlow: 99.8,
                            },
                        },
                        {
                            ruleName: 'DAILY_VOLUME',
                            action: 'BUY',
                            condition: 'VOLUME_GREEN_HEAVY',
                            values: {
                                volume: 2500000,
                                prevVolume: 1400000,
                                volumeSma: 1600000,
                                prevVolumeSma: 1550000,
                            },
                        },
                        {
                            ruleName: 'DAILY_CANDLESTICK',
                            action: 'BUY',
                            condition: 'CANDLESTICK_HAMMER',
                            values: {
                                open: 182.4,
                                high: 183.1,
                                low: 178.2,
                                close: 182.9,
                            },
                        },
                    ],
                }}
            />
        );

        expect(screen.getByText('Trade Decision')).toBeInTheDocument();
        expect(screen.getByTestId('trade-decision-date')).toHaveTextContent('MON, NOV 30, 2026');

        // Both blocks have all four columns: Indicator, Values, Setup, Decision
        const leftTable = screen.getByTestId('trade-decision-rules-table-left');
        const rightTable = screen.getByTestId('trade-decision-rules-table-right');
        for (const table of [leftTable, rightTable]) {
            expect(table).toHaveTextContent('Indicator');
            expect(table).toHaveTextContent('Values');
            expect(table).toHaveTextContent('Setup');
            expect(table).toHaveTextContent('Decision');
        }

        // Left block: MACD, Stochastic, RSI with Previous & Current columns
        expect(leftTable).toHaveTextContent('MACD (12, 26, 9) · Weekly');
        expect(leftTable).toHaveTextContent('Stochastic (14, 3, 3) · Daily');
        expect(leftTable).toHaveTextContent('RSI (14) · Daily');
        expect(within(leftTable).getAllByText('Positive Crossover')).toHaveLength(2);
        expect(within(leftTable).getByText('Uptick')).toBeInTheDocument();

        const macdTable = screen.getByTestId('rule-values-table-WEEKLY_MACD');
        expect(macdTable).toHaveTextContent('Previous');
        expect(macdTable).toHaveTextContent('Current');
        expect(macdTable).toHaveTextContent('9.80');
        expect(macdTable).toHaveTextContent('12.34');

        // Right block: EMA, Volume & Candlestick without Previous column
        expect(rightTable).toHaveTextContent('EMA (5, 13, 26) · Daily');
        expect(rightTable).toHaveTextContent('Volume (SMA 20) · Daily');
        expect(rightTable).toHaveTextContent('Candlestick Pattern · Daily');
        expect(rightTable).toHaveTextContent('Positive Crossover');
        expect(rightTable).toHaveTextContent('Green Heavy');
        expect(rightTable).toHaveTextContent('Hammer');
        expect(rightTable).not.toHaveTextContent('Previous');

        // EMA mini-table lists Price (107.25) sorted descending among EMA 5 (110.50), EMA 13 (105.10), EMA 26 (100.25)
        const emaTable = screen.getByTestId('rule-values-table-DAILY_EMA');
        const emaRows = within(emaTable).getAllByRole('row').slice(1);
        expect(emaRows.map((row) => row.textContent)).toEqual([
            'EMA 5110.50',
            'Price107.25',
            'EMA 13105.10',
            'EMA 26100.25',
        ]);

        // Volume mini-table lists current Volume & Vol SMA 20 without Previous values
        const volumeTable = screen.getByTestId('rule-values-table-DAILY_VOLUME');
        expect(volumeTable).toHaveTextContent('Volume');
        expect(volumeTable).toHaveTextContent('2,500,000');
        expect(volumeTable).toHaveTextContent('Vol SMA 20');
        expect(volumeTable).toHaveTextContent('1,600,000');
        expect(volumeTable).not.toHaveTextContent('1,400,000');

        // Candlestick mini-table lists current OHLC values
        const candlestickTable = screen.getByTestId('rule-values-table-DAILY_CANDLESTICK');
        expect(candlestickTable).toHaveTextContent('Open');
        expect(candlestickTable).toHaveTextContent('182.40');
        expect(candlestickTable).toHaveTextContent('High');
        expect(candlestickTable).toHaveTextContent('183.10');
        expect(candlestickTable).toHaveTextContent('Low');
        expect(candlestickTable).toHaveTextContent('178.20');
        expect(candlestickTable).toHaveTextContent('Close');
        expect(candlestickTable).toHaveTextContent('182.90');
    });

    it('renders loading, empty, and error states gracefully', () => {
        const { rerender } = render(<TradeDecisionCard decision={null} loading={true} />);
        expect(screen.getByText('Loading decision...')).toBeInTheDocument();

        rerender(<TradeDecisionCard decision={null} loading={false} />);
        expect(screen.getByText('No trade decision rules available.')).toBeInTheDocument();

        rerender(<TradeDecisionCard decision={null} error="unavailable" />);
        expect(screen.getByText('Decision unavailable')).toBeInTheDocument();
    });
});
