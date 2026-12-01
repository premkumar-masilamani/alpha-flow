import React from 'react';
import { TrendingUp, TrendingDown } from 'lucide-react';
import type { LatestTradeDecision, TradeAction } from '../services/api';

const RULE_LABELS: Record<string, string> = {
    WEEKLY_MACD: 'Weekly MACD',
    DAILY_STOCHASTIC: 'Daily Stochastic',
    DAILY_RSI: 'Daily RSI',
};

const ACTION_BADGE_STYLES: Record<TradeAction, { pill: string; dot: string }> = {
    BUY: {
        pill: 'bg-emerald-950/60 border-emerald-700/60 text-emerald-300',
        dot: 'bg-emerald-400',
    },
    SELL: {
        pill: 'bg-rose-950/60 border-rose-700/60 text-rose-300',
        dot: 'bg-rose-400',
    },
    HOLD: {
        pill: 'bg-amber-950/50 border-amber-700/50 text-amber-300',
        dot: 'bg-amber-400',
    },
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
        <div className="bg-slate-900/60 border border-slate-800 rounded-lg p-4 shadow-lg backdrop-blur flex flex-col gap-3">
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
                    className="pt-2.5 border-t border-slate-800/80 flex flex-wrap items-center gap-2.5 text-xs"
                >
                    <span className="text-slate-400 font-semibold uppercase tracking-wider">
                        Trade Decision
                    </span>

                    {tradeDecisionLoading ? (
                        <span className="px-2.5 py-1 rounded border border-slate-700 bg-slate-800/70 text-slate-400 font-mono animate-pulse">
                            Loading decision...
                        </span>
                    ) : tradeDecisionError ? (
                        <span className="px-2.5 py-1 rounded border border-rose-800/60 bg-rose-950/40 text-rose-300 font-mono">
                            Decision unavailable
                        </span>
                    ) : tradeDecision ? (
                        <>
                            <span
                                data-testid="trade-decision-badge"
                                className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded border font-bold font-mono ${ACTION_BADGE_STYLES[tradeDecision.decision].pill}`}
                            >
                                <span
                                    className={`w-2 h-2 rounded-full ${ACTION_BADGE_STYLES[tradeDecision.decision].dot}`}
                                />
                                <span>{tradeDecision.decision}</span>
                            </span>
                            <span className="text-slate-500 font-mono">{tradeDecision.date}</span>
                            <div className="flex flex-wrap items-center gap-2">
                                {tradeDecision.rules.map((rule) => (
                                    <span
                                        key={rule.ruleName}
                                        className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded border border-slate-700/80 bg-slate-800/60 text-slate-300 font-mono"
                                    >
                                        <span className="text-slate-400">
                                            {formatRuleName(rule.ruleName)}:
                                        </span>
                                        <span
                                            className={`font-semibold ${
                                                rule.action === 'BUY'
                                                    ? 'text-emerald-400'
                                                    : rule.action === 'SELL'
                                                        ? 'text-rose-400'
                                                        : 'text-amber-300'
                                            }`}
                                        >
                                            {rule.action}
                                        </span>
                                        <span className="text-slate-400">
                                            ({formatCondition(rule.condition)})
                                        </span>
                                    </span>
                                ))}
                            </div>
                        </>
                    ) : (
                        <span className="px-2.5 py-1 rounded border border-slate-700 bg-slate-800/60 text-slate-400 font-mono">
                            No Signal
                        </span>
                    )}
                </div>
            )}
        </div>
    );
};

export default PriceSummaryBanner;
