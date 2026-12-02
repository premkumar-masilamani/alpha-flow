import { render, screen } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import TradeDecisionCard from './TradeDecisionCard';
import TradeDecisionBadge from './TradeDecisionBadge';

describe('TradeDecisionBadge Component', () => {
    it('renders prominent BUY/SELL/HOLD buttons with active state', () => {
        render(
            <TradeDecisionBadge
                decision={{
                    date: '2026-11-30',
                    decision: 'BUY',
                    rules: [],
                }}
            />
        );

        expect(screen.getByTestId('trade-decision-btn-buy')).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByTestId('trade-decision-btn-sell')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByTestId('trade-decision-btn-hold')).toHaveAttribute('aria-pressed', 'false');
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
    it('renders right-aligned date badge, value tables, and plain setup column', () => {
        render(
            <TradeDecisionCard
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
                            condition: 'EMA_BULLISH_ALIGNMENT',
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
                    ],
                }}
            />
        );

        expect(screen.getByText('Trade Decision')).toBeInTheDocument();
        expect(screen.getByTestId('trade-decision-date')).toHaveTextContent('MON, NOV 30, 2026');

        const mainTable = screen.getByTestId('trade-decision-rules-table');
        expect(mainTable).toHaveTextContent('Indicator');
        expect(mainTable).toHaveTextContent('Values');
        expect(mainTable).toHaveTextContent('Setup');
        expect(mainTable).toHaveTextContent('Decision');
        expect(screen.getAllByText('Positive Crossover')).toHaveLength(2);
        expect(screen.getByText('Uptick')).toBeInTheDocument();
        expect(screen.getByText('Bullish Alignment')).toBeInTheDocument();
        expect(screen.getByText('Green Heavy')).toBeInTheDocument();

        const macdTable = screen.getByTestId('rule-values-table-WEEKLY_MACD');
        expect(macdTable).toHaveTextContent('Value');
        expect(macdTable).toHaveTextContent('Previous');
        expect(macdTable).toHaveTextContent('Current');
        expect(macdTable).toHaveTextContent('MACD');
        expect(macdTable).toHaveTextContent('9.80');
        expect(macdTable).toHaveTextContent('12.34');
        expect(macdTable).toHaveTextContent('Signal');
        expect(macdTable).toHaveTextContent('10.00');
        expect(macdTable).toHaveTextContent('10.12');

        const stochTable = screen.getByTestId('rule-values-table-DAILY_STOCHASTIC');
        expect(stochTable).toHaveTextContent('%K');
        expect(stochTable).toHaveTextContent('55.40');
        expect(stochTable).toHaveTextContent('64.20');
        expect(stochTable).toHaveTextContent('%D');
        expect(stochTable).toHaveTextContent('57.20');
        expect(stochTable).toHaveTextContent('58.10');

        const rsiTable = screen.getByTestId('rule-values-table-DAILY_RSI');
        expect(rsiTable).toHaveTextContent('RSI');
        expect(rsiTable).toHaveTextContent('57.80');
        expect(rsiTable).toHaveTextContent('61.45');

        const emaTable = screen.getByTestId('rule-values-table-DAILY_EMA');
        expect(emaTable).toHaveTextContent('EMA 5');
        expect(emaTable).toHaveTextContent('108.20');
        expect(emaTable).toHaveTextContent('110.50');
        expect(emaTable).toHaveTextContent('EMA 13');
        expect(emaTable).toHaveTextContent('104.00');
        expect(emaTable).toHaveTextContent('105.10');
        expect(emaTable).toHaveTextContent('EMA 26');
        expect(emaTable).toHaveTextContent('99.80');
        expect(emaTable).toHaveTextContent('100.25');

        const volumeTable = screen.getByTestId('rule-values-table-DAILY_VOLUME');
        expect(volumeTable).toHaveTextContent('Volume');
        expect(volumeTable).toHaveTextContent('1,400,000');
        expect(volumeTable).toHaveTextContent('2,500,000');
        expect(volumeTable).toHaveTextContent('Vol SMA 20');
        expect(volumeTable).toHaveTextContent('1,550,000');
        expect(volumeTable).toHaveTextContent('1,600,000');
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
