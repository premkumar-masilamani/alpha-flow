import React, { useState, useMemo } from 'react';
import { ChevronDown, ChevronRight, AlertTriangle } from 'lucide-react';
import type { Ticker, TickerType, Country, TradeAction, TradeConviction } from '../services/api';

const DECISION_ROW_STYLES: Record<TradeAction, { default: string; selected: string }> = {
    BUY: {
        default: 'border-l-4 border-emerald-400/60 bg-emerald-500/10 hover:bg-emerald-500/20 text-emerald-300',
        selected: 'border-l-4 border-emerald-400 bg-emerald-500/25 text-emerald-200 ring-1 ring-inset ring-emerald-400/40',
    },
    SELL: {
        default: 'border-l-4 border-rose-400/60 bg-rose-500/10 hover:bg-rose-500/20 text-rose-300',
        selected: 'border-l-4 border-rose-400 bg-rose-500/25 text-rose-200 ring-1 ring-inset ring-rose-400/40',
    },
    HOLD: {
        default: 'border-l-4 border-amber-400/60 bg-amber-500/10 hover:bg-amber-500/20 text-amber-300',
        selected: 'border-l-4 border-amber-400 bg-amber-500/25 text-amber-200 ring-1 ring-inset ring-amber-400/40',
    },
};

const DECISION_DOT_STYLES: Record<TradeAction, string> = {
    BUY: 'bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.9)]',
    SELL: 'bg-rose-400 shadow-[0_0_8px_rgba(251,113,133,0.9)]',
    HOLD: 'bg-amber-400 shadow-[0_0_8px_rgba(251,191,36,0.9)]',
};

const DECISION_SORT_ORDER: Record<TradeAction, number> = {
    BUY: 0,
    SELL: 1,
    HOLD: 2,
};

const getDecisionRank = (decision?: TradeAction | null): number => {
    return decision ? DECISION_SORT_ORDER[decision] : 3;
};

const getConvictionRank = (conviction?: TradeConviction | null): number => {
    if (conviction === 'HIGH') return 0;
    if (conviction === 'CAUTIOUS') return 1;
    return 2;
};

interface SidebarProps {
    tickers: Ticker[];
    selectedTicker: string | null;
    onSelectTicker: (symbol: string) => void;
}

interface SectionGroup {
    key: string;
    header: string;
    country: Country;
    type: TickerType;
    items: Ticker[];
}

const Sidebar: React.FC<SidebarProps> = ({ tickers, selectedTicker, onSelectTicker }) => {
    const [collapsedSections, setCollapsedSections] = useState<Record<string, boolean>>({});

    const toggleSection = (key: string) => {
        setCollapsedSections((prev) => ({
            ...prev,
            [key]: !prev[key]
        }));
    };

    const sections: SectionGroup[] = useMemo(() => {
        const groups = new Map<string, SectionGroup>();

        tickers.forEach((ticker) => {
            const country: Country = ticker.country || 'US';
            const type: TickerType = ticker.type || 'STOCK';
            const key = `${country} - ${type}`;

            if (!groups.has(key)) {
                groups.set(key, {
                    key,
                    header: `${country} - ${type}`,
                    country,
                    type,
                    items: []
                });
            }
            groups.get(key)!.items.push(ticker);
        });

        return Array.from(groups.values())
            .map((group) => ({
                ...group,
                items: [...group.items].sort((a, b) => {
                    const decisionDiff =
                        getDecisionRank(a.tradeDecision) - getDecisionRank(b.tradeDecision);
                    if (decisionDiff !== 0) return decisionDiff;
                    return (
                        getConvictionRank(a.tradeConviction) - getConvictionRank(b.tradeConviction)
                    );
                }),
            }))
            .sort((a, b) => {
                // Show indices first, followed by stocks
                if (a.type !== b.type) {
                    return a.type === 'INDEX' ? -1 : 1;
                }
                // For same type, sort by country/key
                return a.key.localeCompare(b.key);
            });
    }, [tickers]);

    const getTickerRowClasses = (ticker: Ticker, isSelected: boolean): string => {
        if (ticker.tradeDecision) {
            return isSelected
                ? DECISION_ROW_STYLES[ticker.tradeDecision].selected
                : DECISION_ROW_STYLES[ticker.tradeDecision].default;
        }
        return isSelected
            ? 'bg-slate-700 text-white border-l-4 border-blue-500'
            : 'pl-5 hover:bg-slate-700';
    };

    const renderTickerList = (items: Ticker[]) => {
        if (items.length === 0) {
            return (
                <div className="px-5 py-2 text-xs text-slate-500 italic">
                    None available
                </div>
            );
        }

        return (
            <ul>
                {items.map((ticker) => {
                    const isSelected = selectedTicker === ticker.symbol;
                    const decision = ticker.tradeDecision ?? null;
                    return (
                        <li key={ticker.symbol}>
                            <button
                                onClick={() => onSelectTicker(ticker.symbol)}
                                className={`w-full text-left px-4 py-2 transition-colors flex flex-col ${getTickerRowClasses(ticker, isSelected)}`}
                            >
                                <span className="font-medium text-sm flex items-center justify-between w-full gap-1.5">
                                    <span className="truncate">{ticker.symbol}</span>
                                    <span className="inline-flex items-center gap-1.5 shrink-0">
                                        {ticker.isStale && (
                                            <span
                                                className="inline-flex items-center text-amber-400 shrink-0 pointer-events-none"
                                                title="Stale data detected (corporate action)"
                                                aria-label="Stale data detected"
                                            >
                                                <AlertTriangle size={13} />
                                            </span>
                                        )}
                                        {decision && decision !== 'HOLD' && ticker.tradeConviction && (
                                            <span
                                                data-testid={`sidebar-conviction-${ticker.symbol}`}
                                                title={
                                                    ticker.tradeConviction === 'HIGH'
                                                        ? 'High conviction (2% risk)'
                                                        : 'Cautious — light volume (1% risk)'
                                                }
                                                className={`text-[10px] font-mono font-bold px-1 py-0.2 rounded border ${
                                                    ticker.tradeConviction === 'HIGH'
                                                        ? 'border-emerald-500/40 bg-emerald-950/60 text-emerald-300'
                                                        : 'border-amber-500/50 bg-amber-950/60 text-amber-300'
                                                }`}
                                            >
                                                {ticker.tradeConviction === 'HIGH' ? '2%' : '1%'}
                                            </span>
                                        )}
                                        {decision && (
                                            <span
                                                data-testid={`sidebar-decision-dot-${ticker.symbol}`}
                                                title={`Trade Decision: ${decision}`}
                                                aria-label={`Trade Decision: ${decision}`}
                                                className={`w-2 h-2 rounded-full ${DECISION_DOT_STYLES[decision]}`}
                                            />
                                        )}
                                    </span>
                                </span>
                                <span className="text-[10px] text-slate-400 truncate w-full">{ticker.name}</span>
                            </button>
                        </li>
                    );
                })}
            </ul>
        );
    };

    return (
        <div className="w-64 bg-slate-800 text-slate-300 flex flex-col h-full border-r border-slate-700 select-none">
            <div className="p-4 border-b border-slate-700">
                <h2 className="text-sm font-semibold uppercase tracking-wider text-slate-500">Tickers</h2>
            </div>
            <div className="flex-1 overflow-y-auto py-2">
                {sections.map((section) => {
                    const isExpanded = !collapsedSections[section.key];
                    return (
                        <div key={section.key} className="mb-2">
                            <button
                                onClick={() => toggleSection(section.key)}
                                className="w-full flex items-center justify-between px-4 py-2 text-xs font-semibold uppercase tracking-wider text-slate-400 hover:text-slate-200 transition-colors"
                                aria-expanded={isExpanded}
                            >
                                <div className="flex items-center gap-1.5">
                                    {isExpanded ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
                                    <span>{section.header}</span>
                                </div>
                                <span className="bg-slate-700 text-slate-400 text-[10px] px-1.5 py-0.5 rounded-full font-mono">
                                    {section.items.length}
                                </span>
                            </button>
                            {isExpanded && renderTickerList(section.items)}
                        </div>
                    );
                })}
            </div>
        </div>
    );
};

export default Sidebar;
