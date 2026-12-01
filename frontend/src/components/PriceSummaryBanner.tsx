import React from 'react';
import { TrendingUp, TrendingDown } from 'lucide-react';
import type { LatestTradeDecision, TradeAction } from '../services/api';

const TRADE_ACTIONS: TradeAction[] = ['BUY', 'SELL', 'HOLD'];

const RULE_LABELS: Record<string, string> = {
    WEEKLY_MACD: 'MACD (12, 26, 9) · Weekly',
    DAILY_STOCHASTIC: 'Stochastic (14, 3, 3) · Daily',
    DAILY_RSI: 'RSI (14) · Daily',
};

const VALUE_KEY_ORDER: Record<string, string[]> = {
    WEEKLY_MACD: ['macd', 'signal', 'prevMacd', 'prevSignal'],
    DAILY_STOCHASTIC: ['k', 'd', 'prevK', 'prevD'],
    DAILY_RSI: ['rsi', 'prevRsi'],
};

const VALUE_KEY_LABELS: Record<string, string> = {
    macd: 'macd',
    signal: 'signal',
    prevMacd: 'prev macd',
    prevSignal: 'prev signal',
    k: '%K',
    d: '%D',
    prevK: 'prev %K',
    prevD: 'prev %D',
    rsi: 'rsi',
    prevRsi: 'prev rsi',
};

const ACTIVE_BUTTON_STYLES: Record<TradeAction, string> = {
    BUY: 'bg-emerald-500/20 border-emerald-400 text-emerald-300 shadow-[0_0_20px_rgba(16,185,129,0.35)] ring-1 ring-emerald-400/50',
    SELL: 'bg-rose-500/20 border-rose-400 text-rose-300 shadow-[0_0_20px_rgba(244,63,94,0.35)] ring-1 ring-rose-400/50',
    HOLD: 'bg-amber-500/20 border-amber-400 text-amber-300 shadow-[0_0_20px_rgba(245,158,11,0.3)] ring-1 ring-amber-400/50',
};

const ACTIVE_DOT_STYLES: Record<TradeAction, string> = {
    BUY: 'bg-emerald-400 shadow-[0_0_8px_rgba(52,211,153,0.9)]',
    SELL: 'bg-rose-400 shadow-[0_0_8px_rgba(251,113,133,0.9)]',
    HOLD: 'bg-amber-400 shadow-[0_0_8px_rgba(251,191,36,0.9)]',
};

const ROW_DECISION_BADGE_STYLES: Record<TradeAction, string> = {
    BUY: 'bg-emerald-950/70 border-emerald-700/70 text-emerald-300',
    SELL: 'bg-rose-950/70 border-rose-700/70 text-rose-300',
    HOLD: 'bg-amber-950/60 border-amber-700/60 text-amber-300',
};

const formatRuleName = (ruleName: string): string => {
    return RULE_LABELS[ruleName] ?? ruleName.replace(/_/g, ' ');
};

const formatCondition = (condition: string): string => {
    return condition
        .toLowerCase()
        .split('_')
        .map((word) => (word.length > 0 ? word[0].toUpperCase() + word.slice(1) : word))
        .join(' ');
};

const formatIndicatorValues = (
    ruleName: string,
    values?: Record<string, number>
): string => {
    if (!values || Object.keys(values).length === 0) {
        return '—';
    }
    const preferredOrder = VALUE_KEY_ORDER[ruleName] ?? Object.keys(values).sort();
    const keys = [
        ...preferredOrder.filter((key) => key in values),
        ...Object.keys(values)
            .filter((key) => !preferredOrder.includes(key))
            .sort(),
    ];

    return keys
        .map((key) => {
            const label = VALUE_KEY_LABELS[key] ?? key;
            const formatted = Number(values[key]).toFixed(2);
            return `${label}: ${formatted}`;
        })
        .join(', ');
};

export interface PriceSummaryBannerProps {
    ltp: number | null;
    change?: number | null;
    changePct?: number | null;
    changeSubtitle?: string;
    open: number | null;
    high: number | null;
    low: number | null;
    close: number | null;
    volume?: number | null;
    date?: string | null;
    tradeDecision?: LatestTradeDecision | null;
    tradeDecisionLoading?: boolean;
    tradeDecisionError?: string | null;
}

export const PriceSummaryBanner: React.FC<PriceSummaryBannerProps> = ({
    ltp,
    change = null,
    changePct = null,
    changeSubtitle,
    open,
    high,
    low,
    close,
    volume,
    date,
    tradeDecision,
    tradeDecisionLoading = false,
    tradeDecisionError = null,
}) => {
    const hasValidChange =
        change !== null &&
        change !== undefined &&
        changePct !== null &&
        changePct !== undefined &&
        !isNaN(change) &&
        !isNaN(changePct);

    const isPositive = (change ?? 0) >= 0;
    const showTradeDecisionSection =
        tradeDecisionLoading || tradeDecisionError !== null || tradeDecision !== undefined;

    return (
        <div className="bg-slate-900/60 border border-slate-800 rounded-lg p-4 shadow-lg backdrop-blur flex flex-col gap-4">
            <div className="flex flex-wrap items-center justify-between gap-4">
                <div className="flex items-center gap-6">
                    <div>
                        <div className="text-xs font-semibold text-slate-400 uppercase tracking-wider">
                            Last Traded Price
                        </div>
                        <div className="text-2xl font-bold font-mono text-white mt-0.5">
                            {ltp !== null && ltp !== undefined
                                ? Number(ltp).toLocaleString(undefined, {
                                    minimumFractionDigits: 2,
                                    maximumFractionDigits: 2,
                                })
                                : '—'}
                        </div>
                    </div>
                    <div>
                        <div className="text-xs font-semibold text-slate-400 uppercase tracking-wider">
                            Change{' '}
                            {changeSubtitle && (
                                <span className="text-[10px] text-slate-500 font-normal lowercase">
                                    {changeSubtitle}
                                </span>
                            )}
                        </div>
                        {hasValidChange ? (
                            <div
                                className={`text-base font-bold font-mono flex items-center gap-1 mt-0.5 ${
                                    isPositive ? 'text-emerald-400' : 'text-rose-400'
                                }`}
                            >
                                {isPositive ? <TrendingUp size={16} /> : <TrendingDown size={16} />}
                                <span>
                                    {isPositive ? '+' : ''}
                                    {change!.toFixed(2)} ({isPositive ? '+' : ''}
                                    {changePct!.toFixed(2)}%)
                                </span>
                            </div>
                        ) : (
                            <div className="text-base font-bold font-mono text-slate-400 mt-0.5">—</div>
                        )}
                    </div>
                </div>

                <div className="flex flex-wrap items-center gap-4 text-xs font-mono">
                    <div className="bg-slate-800/80 px-3 py-1.5 rounded border border-slate-700">
                        <span className="text-slate-400 mr-1.5">Open:</span>
                        <span className="text-slate-200 font-semibold">
                            {open !== null && open !== undefined ? Number(open).toFixed(2) : '—'}
                        </span>
                    </div>
                    <div className="bg-slate-800/80 px-3 py-1.5 rounded border border-slate-700">
                        <span className="text-slate-400 mr-1.5">High:</span>
                        <span className="text-slate-200 font-semibold">
                            {high !== null && high !== undefined ? Number(high).toFixed(2) : '—'}
                        </span>
                    </div>
                    <div className="bg-slate-800/80 px-3 py-1.5 rounded border border-slate-700">
                        <span className="text-slate-400 mr-1.5">Low:</span>
                        <span className="text-slate-200 font-semibold">
                            {low !== null && low !== undefined ? Number(low).toFixed(2) : '—'}
                        </span>
                    </div>
                    <div className="bg-slate-800/80 px-3 py-1.5 rounded border border-slate-700">
                        <span className="text-slate-400 mr-1.5">Close:</span>
                        <span className="text-slate-200 font-semibold">
                            {close !== null && close !== undefined ? Number(close).toFixed(2) : '—'}
                        </span>
                    </div>
                    {volume !== undefined && (
                        <div className="bg-slate-800/80 px-3 py-1.5 rounded border border-slate-700">
                            <span className="text-slate-400 mr-1.5">Vol:</span>
                            <span className="text-slate-200 font-semibold">
                                {volume !== null ? Number(volume).toLocaleString() : '—'}
                            </span>
                        </div>
                    )}
                    {date && date !== 'N/A' && (
                        <span className="px-2.5 py-1 text-xs font-bold uppercase select-none rounded bg-blue-900/40 border border-blue-800/50 text-blue-300 font-mono">
                            {date}
                        </span>
                    )}
                </div>
            </div>

            {showTradeDecisionSection && (
                <div
                    data-testid="trade-decision-section"
                    className="pt-3.5 border-t border-slate-800/80 flex flex-col gap-3"
                >
                    <div className="flex flex-wrap items-center justify-between gap-3">
                        <div className="flex items-center gap-3">
                            <span className="text-xs font-bold text-slate-300 uppercase tracking-wider">
                                Trade Decision
                            </span>
                            {tradeDecision && (
                                <span className="text-xs font-mono text-slate-400 bg-slate-800/70 border border-slate-700/70 px-2 py-0.5 rounded">
                                    {tradeDecision.date}
                                </span>
                            )}
                        </div>

                        {tradeDecisionLoading ? (
                            <span className="px-3 py-1.5 rounded-md border border-slate-700 bg-slate-800/70 text-xs text-slate-400 font-mono animate-pulse">
                                Loading decision...
                            </span>
                        ) : tradeDecisionError ? (
                            <span className="px-3 py-1.5 rounded-md border border-rose-800/60 bg-rose-950/40 text-xs text-rose-300 font-mono">
                                Decision unavailable
                            </span>
                        ) : tradeDecision ? (
                            <div
                                data-testid="trade-decision-badge"
                                className="flex flex-wrap items-center gap-2.5"
                                role="group"
                                aria-label="Trade Decision Signal"
                            >
                                {TRADE_ACTIONS.map((action) => {
                                    const isActive = tradeDecision.decision === action;
                                    return (
                                        <button
                                            key={action}
                                            type="button"
                                            aria-pressed={isActive}
                                            data-testid={`trade-decision-btn-${action.toLowerCase()}`}
                                            className={`inline-flex items-center gap-2 px-6 py-2 rounded-lg border-2 text-sm font-extrabold font-mono tracking-widest uppercase transition-all cursor-default select-none ${
                                                isActive
                                                    ? ACTIVE_BUTTON_STYLES[action]
                                                    : 'bg-slate-950/60 border-slate-800 text-slate-600 opacity-50'
                                            }`}
                                        >
                                            <span
                                                className={`w-2.5 h-2.5 rounded-full ${
                                                    isActive
                                                        ? ACTIVE_DOT_STYLES[action]
                                                        : 'bg-slate-700'
                                                }`}
                                            />
                                            <span>{action}</span>
                                        </button>
                                    );
                                })}
                            </div>
                        ) : (
                            <span className="px-3 py-1.5 rounded-md border border-slate-700 bg-slate-800/60 text-xs text-slate-400 font-mono">
                                No Signal
                            </span>
                        )}
                    </div>

                    {!tradeDecisionLoading &&
                        !tradeDecisionError &&
                        tradeDecision &&
                        tradeDecision.rules.length > 0 && (
                        <div className="overflow-x-auto rounded-lg border border-slate-800 bg-slate-950/60">
                            <table
                                data-testid="trade-decision-rules-table"
                                className="w-full text-left text-xs border-collapse"
                            >
                                <thead>
                                    <tr className="border-b border-slate-800 bg-slate-900/80 text-slate-400 uppercase tracking-wider text-[11px]">
                                        <th className="py-2 px-3 font-semibold">Indicator</th>
                                        <th className="py-2 px-3 font-semibold">Setup</th>
                                        <th className="py-2 px-3 font-semibold">Values</th>
                                        <th className="py-2 px-3 font-semibold text-right">
                                                Decision
                                        </th>
                                    </tr>
                                </thead>
                                <tbody className="divide-y divide-slate-800/70">
                                    {tradeDecision.rules.map((rule) => (
                                        <tr
                                            key={rule.ruleName}
                                            className="hover:bg-slate-900/40 transition-colors"
                                        >
                                            <td className="py-2 px-3 font-semibold text-slate-200 whitespace-nowrap">
                                                {formatRuleName(rule.ruleName)}
                                            </td>
                                            <td className="py-2 px-3 text-slate-300 whitespace-nowrap">
                                                {formatCondition(rule.condition)}
                                            </td>
                                            <td className="py-2 px-3 font-mono text-slate-300">
                                                {formatIndicatorValues(rule.ruleName, rule.values)}
                                            </td>
                                            <td className="py-2 px-3 text-right whitespace-nowrap">
                                                <span
                                                    className={`inline-block px-2.5 py-0.5 rounded border font-bold font-mono text-[11px] ${ROW_DECISION_BADGE_STYLES[rule.action]}`}
                                                >
                                                    {rule.action}
                                                </span>
                                            </td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    )}
                </div>
            )}
        </div>
    );
};

export default PriceSummaryBanner;
