import { render, screen } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import TradeDecisionCard from './TradeDecisionCard';

describe('TradeDecisionCard Component', () => {
    it('renders prominent BUY/SELL/HOLD buttons and per-indicator value tables with color-coded setup', () => {
        render(
            <TradeDecisionCard
                decision={{
                    date: '2026-11-28',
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
                    ],
                }}
            />
        );

        expect(screen.getByText('Trade Decision')).toBeInTheDocument();
        expect(screen.getByTestId('trade-decision-btn-buy')).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByTestId('trade-decision-btn-sell')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByTestId('trade-decision-btn-hold')).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByText('2026-11-28')).toBeInTheDocument();

        const macdTable = screen.getByTestId('rule-values-table-WEEKLY_MACD');
        expect(macdTable).toHaveTextContent('Value');
        expect(macdTable).toHaveTextContent('Previous');
        expect(macdTable).toHaveTextContent('Current');
        expect(macdTable).toHaveTextContent('Setup');
        expect(macdTable).toHaveTextContent('MACD');
        expect(macdTable).toHaveTextContent('9.80');
        expect(macdTable).toHaveTextContent('12.34');
        expect(macdTable).toHaveTextContent('Signal');
        expect(macdTable).toHaveTextContent('10.00');
        expect(macdTable).toHaveTextContent('10.12');
        expect(macdTable).toHaveTextContent('Positive Crossover');

        const stochTable = screen.getByTestId('rule-values-table-DAILY_STOCHASTIC');
        expect(stochTable).toHaveTextContent('%K');
        expect(stochTable).toHaveTextContent('55.40');
        expect(stochTable).toHaveTextContent('64.20');
        expect(stochTable).toHaveTextContent('%D');
        expect(stochTable).toHaveTextContent('57.20');
        expect(stochTable).toHaveTextContent('58.10');
        expect(stochTable).toHaveTextContent('Positive Crossover');

        const rsiTable = screen.getByTestId('rule-values-table-DAILY_RSI');
        expect(rsiTable).toHaveTextContent('RSI');
        expect(rsiTable).toHaveTextContent('57.80');
        expect(rsiTable).toHaveTextContent('61.45');
        expect(rsiTable).toHaveTextContent('Uptick');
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
