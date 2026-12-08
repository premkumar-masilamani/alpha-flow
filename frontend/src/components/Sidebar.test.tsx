import { render, screen, fireEvent } from '@testing-library/react';
import { describe, it, expect, vi } from 'vitest';
import Sidebar from './Sidebar';
import type { Ticker } from '../services/api';

describe('Sidebar Component', () => {
    const mockTickers: Ticker[] = [
        { id: 1, symbol: '^GSPC', name: 'S&P 500', type: 'INDEX', country: 'US' },
        { id: 2, symbol: '^NSEI', name: 'NIFTY 50', type: 'INDEX', country: 'IN' },
        { id: 3, symbol: 'AAPL', name: 'Apple Inc.', type: 'STOCK', country: 'US' },
        { id: 4, symbol: 'MSFT', name: 'Microsoft Corporation', type: 'STOCK', country: 'US' },
        { id: 5, symbol: 'TSLA', name: 'Tesla Inc.' }
    ];

    it('renders sections with "country - ticker_type" headers, indices first followed by stocks', () => {
        render(
            <Sidebar
                tickers={mockTickers}
                selectedTicker={null}
                onSelectTicker={vi.fn()}
            />
        );

        const inIndexHeading = screen.getByText('IN - INDEX');
        const usIndexHeading = screen.getByText('US - INDEX');
        const usStockHeading = screen.getByText('US - STOCK');

        expect(inIndexHeading).toBeInTheDocument();
        expect(usIndexHeading).toBeInTheDocument();
        expect(usStockHeading).toBeInTheDocument();

        // Verify order: INDEX sections appear before STOCK sections in DOM
        const headings = screen.getAllByRole('button', { name: /(IN|US) - (INDEX|STOCK)/i });
        expect(headings[0]).toHaveTextContent('IN - INDEX');
        expect(headings[1]).toHaveTextContent('US - INDEX');
        expect(headings[2]).toHaveTextContent('US - STOCK');

        // Verify all tickers are rendered
        mockTickers.forEach((ticker) => {
            expect(screen.getByText(ticker.symbol)).toBeInTheDocument();
            expect(screen.getByText(ticker.name)).toBeInTheDocument();
        });

        // Verify count badges
        expect(screen.getAllByText('1')).toHaveLength(2); // IN - INDEX (1) and US - INDEX (1)
        expect(screen.getByText('3')).toBeInTheDocument(); // US - STOCK (3 tickers)
    });

    it('collapses and expands sections when header is clicked', () => {
        render(
            <Sidebar
                tickers={mockTickers}
                selectedTicker={null}
                onSelectTicker={vi.fn()}
            />
        );

        // Initially expanded
        expect(screen.getByText('^NSEI')).toBeInTheDocument();

        // Click IN - INDEX header button to collapse
        const inIndexButton = screen.getByRole('button', { name: /IN - INDEX/i });
        fireEvent.click(inIndexButton);

        // NIFTY 50 should now be hidden
        expect(screen.queryByText('^NSEI')).not.toBeInTheDocument();

        // Other sections should still be visible
        expect(screen.getByText('^GSPC')).toBeInTheDocument();
        expect(screen.getByText('AAPL')).toBeInTheDocument();

        // Click again to expand
        fireEvent.click(inIndexButton);
        expect(screen.getByText('^NSEI')).toBeInTheDocument();
    });

    it('applies selected classes to the active ticker', () => {
        render(
            <Sidebar
                tickers={mockTickers}
                selectedTicker="AAPL"
                onSelectTicker={vi.fn()}
            />
        );

        const aaplButton = screen.getByText('AAPL').closest('button');
        const msftButton = screen.getByText('MSFT').closest('button');

        expect(aaplButton).toHaveClass('bg-slate-700', 'text-white', 'border-l-4', 'border-blue-500');
        expect(msftButton).not.toHaveClass('bg-slate-700', 'text-white', 'border-l-4', 'border-blue-500');
        expect(msftButton).toHaveClass('pl-5');
    });

    it('calls onSelectTicker when an index or stock ticker is clicked', () => {
        const handleSelectTicker = vi.fn();
        render(
            <Sidebar
                tickers={mockTickers}
                selectedTicker={null}
                onSelectTicker={handleSelectTicker}
            />
        );

        const nseiButton = screen.getByText('^NSEI').closest('button');
        expect(nseiButton).toBeInTheDocument();
        fireEvent.click(nseiButton!);
        expect(handleSelectTicker).toHaveBeenCalledWith('^NSEI');

        const aaplButton = screen.getByText('AAPL').closest('button');
        expect(aaplButton).toBeInTheDocument();
        fireEvent.click(aaplButton!);
        expect(handleSelectTicker).toHaveBeenCalledWith('AAPL');
    });

    it('renders a non-clickable stale indicator icon next to stale tickers only', () => {
        const handleSelectTicker = vi.fn();
        const tickersWithStale: Ticker[] = [
            { id: 1, symbol: 'NVDA', name: 'NVIDIA Corp', type: 'STOCK', country: 'US', isStale: true },
            { id: 2, symbol: 'AAPL', name: 'Apple Inc.', type: 'STOCK', country: 'US', isStale: false }
        ];

        render(
            <Sidebar
                tickers={tickersWithStale}
                selectedTicker={null}
                onSelectTicker={handleSelectTicker}
            />
        );

        const staleIcons = screen.getAllByLabelText('Stale data detected');
        expect(staleIcons).toHaveLength(1);
        expect(staleIcons[0].tagName).toBe('SPAN');
        expect(staleIcons[0]).toHaveClass('pointer-events-none');

        const nvdaButton = screen.getByText('NVDA').closest('button');
        fireEvent.click(nvdaButton!);
        expect(handleSelectTicker).toHaveBeenCalledWith('NVDA');
    });

    it('color-codes tickers, renders glowing dots, and orders tickers BUY -> SELL -> HOLD within each category', () => {
        const tickersWithDecisions: Ticker[] = [
            { id: 4, symbol: 'TSLA', name: 'Tesla Inc.', type: 'STOCK', country: 'US', tradeDecision: null },
            { id: 3, symbol: 'MSFT', name: 'Microsoft Corp', type: 'STOCK', country: 'US', tradeDecision: 'HOLD', tradeConviction: null },
            { id: 2, symbol: 'AAPL', name: 'Apple Inc.', type: 'STOCK', country: 'US', tradeDecision: 'SELL', tradeConviction: 'CAUTIOUS' },
            { id: 1, symbol: 'NVDA', name: 'NVIDIA Corp', type: 'STOCK', country: 'US', tradeDecision: 'BUY', tradeConviction: 'HIGH' },
        ];

        render(
            <Sidebar
                tickers={tickersWithDecisions}
                selectedTicker="NVDA"
                onSelectTicker={vi.fn()}
            />
        );

        const tickerButtons = screen
            .getAllByRole('button')
            .filter((btn) => !btn.textContent?.includes('US - STOCK'));
        expect(tickerButtons.map((btn) => btn.textContent)).toEqual([
            'NVDA2%NVIDIA Corp',
            'AAPL1%Apple Inc.',
            'MSFTMicrosoft Corp',
            'TSLATesla Inc.',
        ]);

        const nvdaButton = screen.getByText('NVDA').closest('button');
        const aaplButton = screen.getByText('AAPL').closest('button');
        const msftButton = screen.getByText('MSFT').closest('button');
        const tslaButton = screen.getByText('TSLA').closest('button');

        expect(nvdaButton).toHaveClass('border-emerald-400', 'bg-emerald-500/25', 'text-emerald-200');
        expect(aaplButton).toHaveClass('border-rose-400/60', 'bg-rose-500/10', 'text-rose-300');
        expect(msftButton).toHaveClass('border-amber-400/60', 'bg-amber-500/10', 'text-amber-300');
        expect(tslaButton).toHaveClass('pl-5');

        expect(screen.getByTestId('sidebar-decision-dot-NVDA')).toHaveClass('bg-emerald-400');
        expect(screen.getByTestId('sidebar-decision-dot-AAPL')).toHaveClass('bg-rose-400');
        expect(screen.getByTestId('sidebar-decision-dot-MSFT')).toHaveClass('bg-amber-400');
        expect(screen.queryByTestId('sidebar-decision-dot-TSLA')).not.toBeInTheDocument();
    });
});
