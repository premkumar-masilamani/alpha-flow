import { render, screen } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import PriceSummaryBanner from './PriceSummaryBanner';

describe('PriceSummaryBanner Component', () => {
    it('renders prices, positive change with icon, OHLCV, and static date badge', () => {
        render(
            <PriceSummaryBanner
                ltp={2450.5}
                change={25.5}
                changePct={1.05}
                changeSubtitle="(vs open)"
                open={2425.0}
                high={2460.0}
                low={2420.0}
                close={2450.5}
                volume={1500000}
                date="FRI, OCT 16, 2026"
            />
        );

        // LTP
        expect(screen.getByText('Last Traded Price')).toBeInTheDocument();
        expect(screen.getByText('2,450.50')).toBeInTheDocument();

        // Change
        expect(screen.getByText('(vs open)')).toBeInTheDocument();
        expect(screen.getByText('+25.50 (+1.05%)')).toBeInTheDocument();

        // OHLCV
        expect(screen.getByText('Open:').parentElement).toHaveTextContent('Open:2425.00');
        expect(screen.getByText('High:').parentElement).toHaveTextContent('High:2460.00');
        expect(screen.getByText('Low:').parentElement).toHaveTextContent('Low:2420.00');
        expect(screen.getByText('Close:').parentElement).toHaveTextContent('Close:2450.50');
        expect(screen.getByText('Vol:').parentElement).toHaveTextContent('Vol:1,500,000');

        // Static date badge
        expect(screen.getByText('FRI, OCT 16, 2026')).toBeInTheDocument();
    });

    it('renders negative change with minus sign and negative percentage', () => {
        render(
            <PriceSummaryBanner
                ltp={1980.25}
                change={-20.75}
                changePct={-1.04}
                open={2001.0}
                high={2005.0}
                low={1975.0}
                close={1980.25}
            />
        );

        expect(screen.getByText('-20.75 (-1.04%)')).toBeInTheDocument();
    });

    it('handles null / empty state gracefully with dashes', () => {
        render(
            <PriceSummaryBanner
                ltp={null}
                change={null}
                changePct={null}
                open={null}
                high={null}
                low={null}
                close={null}
                date="MON, OCT 19, 2026"
            />
        );

        expect(screen.getByText('Last Traded Price').parentElement).toHaveTextContent('Last Traded Price—');
        expect(screen.getByText('Open:').parentElement).toHaveTextContent('Open:—');
        expect(screen.getByText('High:').parentElement).toHaveTextContent('High:—');
        expect(screen.getByText('Low:').parentElement).toHaveTextContent('Low:—');
        expect(screen.getByText('Close:').parentElement).toHaveTextContent('Close:—');
        expect(screen.queryByText('Vol:')).not.toBeInTheDocument();
        expect(screen.getByText('MON, OCT 19, 2026')).toBeInTheDocument();
    });

    it('renders BUY trade decision badge with per-rule breakdown', () => {
        render(
            <PriceSummaryBanner
                ltp={250.0}
                open={248.0}
                high={252.0}
                low={247.0}
                close={250.0}
                tradeDecision={{
                    date: '2026-11-28',
                    decision: 'BUY',
                    rules: [
                        { ruleName: 'WEEKLY_MACD', action: 'BUY', condition: 'POSITIVE_CROSSOVER' },
                        { ruleName: 'DAILY_STOCHASTIC', action: 'BUY', condition: 'POSITIVE_CROSSOVER' },
                        { ruleName: 'DAILY_RSI', action: 'BUY', condition: 'UPTICK' },
                    ],
                }}
            />
        );

        expect(screen.getByTestId('trade-decision-badge')).toHaveTextContent('BUY');
        expect(screen.getByText('2026-11-28')).toBeInTheDocument();
        expect(screen.getByText('Weekly MACD:')).toBeInTheDocument();
        expect(screen.getByText('Daily Stochastic:')).toBeInTheDocument();
        expect(screen.getByText('Daily RSI:')).toBeInTheDocument();
        expect(screen.getAllByText('(Positive Crossover)')).toHaveLength(2);
        expect(screen.getByText('(Uptick)')).toBeInTheDocument();
    });

    it('renders loading, empty, and error states for trade decision', () => {
        const { rerender } = render(
            <PriceSummaryBanner
                ltp={100}
                open={99}
                high={101}
                low={98}
                close={100}
                tradeDecision={null}
                tradeDecisionLoading={true}
            />
        );
        expect(screen.getByText('Loading decision...')).toBeInTheDocument();

        rerender(
            <PriceSummaryBanner
                ltp={100}
                open={99}
                high={101}
                low={98}
                close={100}
                tradeDecision={null}
                tradeDecisionLoading={false}
            />
        );
        expect(screen.getByText('No Signal')).toBeInTheDocument();

        rerender(
            <PriceSummaryBanner
                ltp={100}
                open={99}
                high={101}
                low={98}
                close={100}
                tradeDecision={null}
                tradeDecisionError="unavailable"
            />
        );
        expect(screen.getByText('Decision unavailable')).toBeInTheDocument();
    });
});
