import React from 'react';
import type { LatestTradeDecision, TradeAction, TradeConviction } from '../services/api';

const TRADE_ACTIONS: TradeAction[] = ['BUY', 'SELL', 'HOLD'];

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

const CONVICTION_BADGE: Record<TradeConviction, { label: string; className: string }> = {
    HIGH: {
        label: '2% Risk',
        className: 'bg-emerald-950/60 border-emerald-500/50 text-emerald-300',
    },
    CAUTIOUS: {
        label: '1% Risk · Cautious',
        className: 'bg-amber-950/60 border-amber-500/60 text-amber-300',
    },
};

export interface TradeDecisionBadgeProps {
    decision: LatestTradeDecision | null;
    loading?: boolean;
    error?: string | null;
}

export const TradeDecisionBadge: React.FC<TradeDecisionBadgeProps> = ({
    decision,
    loading = false,
    error = null,
}) => {
    if (loading) {
        return (
            <span className="px-3 py-1.5 rounded-md border border-slate-700 bg-slate-800/70 text-xs text-slate-400 font-mono animate-pulse">
                Loading decision...
            </span>
        );
    }

    if (error) {
        return (
            <span className="px-3 py-1.5 rounded-md border border-rose-800/60 bg-rose-950/40 text-xs text-rose-300 font-mono">
                Decision unavailable
            </span>
        );
    }

    if (!decision) {
        return (
            <span className="px-3 py-1.5 rounded-md border border-slate-700 bg-slate-800/60 text-xs text-slate-400 font-mono">
                No Signal
            </span>
        );
    }

    const convictionBadge =
        decision.decision !== 'HOLD' && decision.conviction
            ? CONVICTION_BADGE[decision.conviction]
            : null;

    return (
        <div
            data-testid="trade-decision-badge"
            className="flex flex-wrap items-center gap-2"
            role="group"
            aria-label="Trade Decision Signal"
        >
            {convictionBadge && (
                <span
                    data-testid="trade-decision-conviction"
                    className={`px-2.5 py-1.5 rounded-md border text-xs font-bold font-mono ${convictionBadge.className}`}
                >
                    {convictionBadge.label}
                </span>
            )}
            {TRADE_ACTIONS.map((action) => {
                const isActive = decision.decision === action;
                return (
                    <button
                        key={action}
                        type="button"
                        aria-pressed={isActive}
                        data-testid={`trade-decision-btn-${action.toLowerCase()}`}
                        className={`inline-flex items-center gap-2 px-4 py-1.5 rounded-lg border-2 text-xs font-extrabold font-mono tracking-widest uppercase transition-all cursor-default select-none ${
                            isActive
                                ? ACTIVE_BUTTON_STYLES[action]
                                : 'bg-slate-950/60 border-slate-800 text-slate-600 opacity-50'
                        }`}
                    >
                        <span
                            className={`w-2 h-2 rounded-full ${
                                isActive ? ACTIVE_DOT_STYLES[action] : 'bg-slate-700'
                            }`}
                        />
                        <span>{action}</span>
                    </button>
                );
            })}
        </div>
    );
};

export default TradeDecisionBadge;
