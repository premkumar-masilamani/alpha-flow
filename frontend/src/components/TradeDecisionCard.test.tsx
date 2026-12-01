import { render, screen } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import TradeDecisionCard from './TradeDecisionCard';

describe('TradeDecisionCard Component', () => {
    it('renders prominent BUY/SELL/HOLD buttons and rules breakdown table with indicator values', () => {
        render(
            <TradeDecisionCard
                decision={{
                    date: '2026-11-28',
                    decision: 'BUY',
                    rules: [
                        {
                            ruleName: 'WEEKLY_MACD',
                            action: 'BUY',
                            condition: 'POSITIVE_CROSSOVER',
                            values: { macd: 12.34, signal: 10.12, prevMacd: 9.8, prevSignal: 10.0 },
                        },
                        {
                            ruleName: 'DAILY_STOCHASTIC',
                            action: 'BUY',
                            condition: 'POSITIVE_CROSSOVER',
                            values: { k: 64.2, d: 58.1, prevK: 55.4, prevD: 57.2 },
                        },
                        {
                            ruleName: 'DAILY_RSI',
                            action: 'BUY',
                            condition: 'UPTICK',
                            values: { rsi: 61.45, prevRsi: 57.8 },
                        },
                    ],
                }}
            />
        );

        expect(screen.getByText('Trade Decision')).toBeInTheDocument();
        expect(screen.getByTestId('trade-decision-btn-buy')).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByTestId('trade-decision-btn-sell')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByTestId('trade-decision-btn-hold')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByText('2026-11-28')).toBeInTheDocument();

        const table = screen.getByTestId('trade-decision-rules-table');
        expect(table).toHaveTextContent('Indicator');
        expect(table).toHaveTextContent('Setup');
        expect(table).toHaveTextContent('Values');
        expect(table).toHaveTextContent('Decision');
        expect(table).toHaveTextContent('MACD (12, 26, 9) · Weekly');
        expect(table).toHaveTextContent('macd: 12.34, signal: 10.12, prev macd: 9.80, prev signal: 10.00');
        expect(table).toHaveTextContent('Stochastic (14, 3, 3) · Daily');
        expect(table).toHaveTextContent('%K: 64.20, %D: 58.10, prev %K: 55.40, prev %D: 57.20');
        expect(table).toHaveTextContent('RSI (14) · Daily');
        expect(table).toHaveTextContent('rsi: 61.45, prev rsi: 57.80');
    });

    it('renders loading, empty, and error states gracefully', () => {
        const { rerender } = render(<TradeDecisionCard decision={null} loading={true} />);
        expect(screen.getByText('Loading decision...')).toBeInTheDocument();

        rerender(<TradeDecisionCard decision={null} loading={false} />);
        expect(screen.getByText('No Signal')).toBeInTheDocument();

        rerender(<TradeDecisionCard decision={null} error="unavailable" />);
        expect(screen.getByText('Decision unavailable')).toBeInTheDocument();
    });
});
