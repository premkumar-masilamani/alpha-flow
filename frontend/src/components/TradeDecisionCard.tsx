import React from 'react';
import type { LatestTradeDecision, TradeAction } from '../services/api';
import { getCandlestickPatternDetails } from '../config/candlestickPatterns';

type TradeDecisionRule = LatestTradeDecision['rules'][number];

const RULE_LABELS: Record<string, string> = {
    WEEKLY_MACD: 'MACD (12, 26, 9) · Weekly',
    DAILY_STOCHASTIC: 'Stochastic (14, 3, 3) · Daily',
    DAILY_RSI: 'RSI (14) · Daily',
    DAILY_EMA: 'EMA (5, 13, 26) · Daily',
    DAILY_VOLUME: 'Volume (SMA 20) · Daily',
    DAILY_CANDLESTICK: 'Candlestick Pattern · Daily',
};

const CONDITION_PREFIXES = ['MACD_', 'STOCHASTIC_', 'RSI_', 'EMA_', 'VOLUME_', 'CANDLESTICK_'];

const SNAPSHOT_RULES = new Set(['DAILY_EMA', 'DAILY_VOLUME', 'DAILY_CANDLESTICK']);

type MetricNumberFormat = 'decimal' | 'integer';

interface MetricRowDef {
    label: string;
    currentKey: string;
    previousKey?: string;
    format?: MetricNumberFormat;
}

const RULE_METRIC_ROWS: Record<string, MetricRowDef[]> = {
    WEEKLY_MACD: [
        { label: 'MACD', currentKey: 'macd', previousKey: 'prevMacd' },
        { label: 'Signal', currentKey: 'signal', previousKey: 'prevSignal' },
    ],
    DAILY_STOCHASTIC: [
        { label: '%K', currentKey: 'k', previousKey: 'prevK' },
        { label: '%D', currentKey: 'd', previousKey: 'prevD' },
    ],
    DAILY_RSI: [
        { label: 'RSI', currentKey: 'rsi', previousKey: 'prevRsi' },
    ],
    DAILY_EMA: [
        { label: 'EMA 5', currentKey: 'emaFast' },
        { label: 'EMA 13', currentKey: 'emaMedium' },
        { label: 'EMA 26', currentKey: 'emaSlow' },
    ],
    DAILY_VOLUME: [
        { label: 'Volume', currentKey: 'volume', format: 'integer' },
        { label: 'Vol SMA 20', currentKey: 'volumeSma', format: 'integer' },
    ],
};

const ROW_DECISION_BADGE_STYLES: Record<TradeAction, string> = {
    BUY: 'bg-emerald-950/70 border-emerald-700/70 text-emerald-300',
    SELL: 'bg-rose-950/70 border-rose-700/70 text-rose-300',
    HOLD: 'bg-amber-950/60 border-amber-700/60 text-amber-300',
};

const formatRuleName = (ruleName: string): string => {
    return RULE_LABELS[ruleName] ?? ruleName.replace(/_/g, ' ');
};

const formatCondition = (condition: string | null | undefined): string => {
    if (!condition) {
        return '—';
    }
    let stripped = condition;
    for (const prefix of CONDITION_PREFIXES) {
        if (stripped.startsWith(prefix)) {
            stripped = stripped.slice(prefix.length);
            break;
        }
    }
    return stripped
        .toLowerCase()
        .split('_')
        .map((word) => (word.length > 0 ? word[0].toUpperCase() + word.slice(1) : word))
        .join(' ');
};

const formatDisplayDate = (dateStr: string): string => {
    const parts = dateStr.split('T')[0].split('-');
    if (parts.length !== 3) {
        return dateStr;
    }
    const year = parseInt(parts[0], 10);
    const month = parseInt(parts[1], 10) - 1;
    const day = parseInt(parts[2], 10);
    const dateObj = new Date(year, month, day);
    if (isNaN(dateObj.getTime())) {
        return dateStr;
    }
    return dateObj
        .toLocaleDateString('en-US', {
            weekday: 'short',
            month: 'short',
            day: '2-digit',
            year: 'numeric',
        })
        .toUpperCase();
};

interface ValueRow {
    label: string;
    previous: number | null;
    current: number | null;
    format: MetricNumberFormat;
    highlight?: 'price' | 'heavy-volume' | 'light-volume';
}

const buildValueRows = (
    ruleName: string,
    values?: Record<string, number>,
    currentPrice?: number | null
): ValueRow[] => {
    if (!values || Object.keys(values).length === 0) {
        return [{ label: '—', previous: null, current: null, format: 'decimal' }];
    }

    if (ruleName === 'DAILY_EMA') {
        const emaDefs = RULE_METRIC_ROWS.DAILY_EMA;
        const rows: ValueRow[] = emaDefs.map((def) => ({
            label: def.label,
            previous: null,
            current: def.currentKey in values ? Number(values[def.currentKey]) : null,
            format: 'decimal',
        }));
        if (currentPrice !== undefined && currentPrice !== null && Number.isFinite(currentPrice)) {
            rows.push({
                label: 'Price',
                previous: null,
                current: Number(currentPrice),
                format: 'decimal',
                highlight: 'price',
            });
        }
        return rows.sort((a, b) => (b.current ?? -Infinity) - (a.current ?? -Infinity));
    }

    if (ruleName === 'DAILY_VOLUME') {
        const volume = 'volume' in values ? Number(values.volume) : null;
        const volumeSma = 'volumeSma' in values ? Number(values.volumeSma) : null;
        const volumeHighlight =
            volume !== null && volumeSma !== null
                ? volume > volumeSma
                    ? 'heavy-volume'
                    : 'light-volume'
                : undefined;
        return [
            {
                label: 'Volume',
                previous: null,
                current: volume,
                format: 'integer',
                highlight: volumeHighlight,
            },
            {
                label: 'Vol SMA 20',
                previous: null,
                current: volumeSma,
                format: 'integer',
            },
        ];
    }

    const definedRows = RULE_METRIC_ROWS[ruleName];
    if (definedRows) {
        return definedRows.map((def) => ({
            label: def.label,
            previous:
                def.previousKey && def.previousKey in values
                    ? Number(values[def.previousKey])
                    : null,
            current: def.currentKey in values ? Number(values[def.currentKey]) : null,
            format: def.format ?? 'decimal',
        }));
    }

    return Object.keys(values)
        .sort()
        .map((key) => ({
            label: key,
            previous: null,
            current: Number(values[key]),
            format: 'decimal' as const,
        }));
};

const formatMetricNumber = (
    val: number | null,
    format: MetricNumberFormat = 'decimal'
): string => {
    if (val === null || !Number.isFinite(val)) {
        return '—';
    }
    return format === 'integer' ? Math.round(val).toLocaleString('en-US') : val.toFixed(2);
};

const currentDeltaClass = (row: ValueRow, showPrevious: boolean): string => {
    if (row.highlight === 'price') {
        return 'text-blue-300';
    }
    if (row.highlight === 'heavy-volume') {
        return 'text-emerald-300';
    }
    if (row.highlight === 'light-volume') {
        return 'text-slate-300';
    }
    if (!showPrevious || row.previous === null || row.current === null) {
        return 'text-slate-200';
    }
    if (row.current > row.previous) {
        return 'text-emerald-300';
    }
    if (row.current < row.previous) {
        return 'text-rose-300';
    }
    return 'text-slate-200';
};

interface RulesTableBlockProps {
    rules: TradeDecisionRule[];
    showPrevious: boolean;
    currentPrice?: number | null;
    testId: string;
}

const RulesTableBlock: React.FC<RulesTableBlockProps> = ({
    rules,
    showPrevious,
    currentPrice,
    testId,
}) => (
    <div className="overflow-x-auto rounded-lg border border-slate-800 bg-slate-950/60">
        <table data-testid={testId} className="w-full text-left text-xs border-collapse">
            <thead>
                <tr className="border-b border-slate-800 bg-slate-900/80 text-slate-400 uppercase tracking-wider text-[11px]">
                    <th className="py-2 px-3 font-semibold">Indicator</th>
                    <th className="py-2 px-3 font-semibold">Values</th>
                    <th className="py-2 px-3 font-semibold">Setup</th>
                    <th className="py-2 px-3 font-semibold text-right">Decision</th>
                </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/70">
                {rules.map((rule) => {
                    const isCandlestickRule = rule.ruleName === 'DAILY_CANDLESTICK';
                    const candlestickDetails =
                        isCandlestickRule && rule.condition
                            ? getCandlestickPatternDetails({
                                  longName: formatCondition(rule.condition),
                              })
                            : null;
                    const valueRows = isCandlestickRule
                        ? []
                        : buildValueRows(rule.ruleName, rule.values, currentPrice);
                    return (
                        <tr
                            key={rule.ruleName}
                            className="hover:bg-slate-900/30 transition-colors align-middle"
                        >
                            <td className="py-2.5 px-3 font-semibold text-slate-200 whitespace-nowrap">
                                {formatRuleName(rule.ruleName)}
                            </td>
                            <td className="py-2 px-3">
                                {isCandlestickRule ? (
                                    <div
                                        data-testid={`rule-values-summary-${rule.ruleName}`}
                                        className="flex flex-col gap-0.5"
                                    >
                                        {candlestickDetails ? (
                                            <>
                                                <span className="font-semibold text-slate-200">
                                                    {candlestickDetails.title.replace(
                                                        /\s*\(\d+\)$/,
                                                        ''
                                                    )}
                                                </span>
                                                <span
                                                    className={`text-[11px] font-medium ${
                                                        candlestickDetails.group.startsWith(
                                                            'bullish'
                                                        )
                                                            ? 'text-emerald-400'
                                                            : 'text-rose-400'
                                                    }`}
                                                >
                                                    {candlestickDetails.groupName}
                                                </span>
                                            </>
                                        ) : (
                                            <span className="text-slate-500">—</span>
                                        )}
                                    </div>
                                ) : (
                                    <table
                                        data-testid={`rule-values-table-${rule.ruleName}`}
                                        className="w-full max-w-xs text-xs border border-slate-800/80 rounded-md overflow-hidden bg-slate-900/50"
                                    >
                                        <thead>
                                            <tr className="bg-slate-900/90 text-[10px] uppercase tracking-wider text-slate-500 border-b border-slate-800/80">
                                                <th className="py-1 px-2.5 font-semibold">Value</th>
                                                {showPrevious && (
                                                    <th className="py-1 px-2.5 font-semibold text-right">
                                                        Previous
                                                    </th>
                                                )}
                                                <th className="py-1 px-2.5 font-semibold text-right">
                                                    Current
                                                </th>
                                            </tr>
                                        </thead>
                                        <tbody className="divide-y divide-slate-800/60">
                                            {valueRows.map((row) => (
                                                <tr
                                                    key={row.label}
                                                    className={
                                                        row.highlight === 'price'
                                                            ? 'bg-blue-950/35'
                                                            : undefined
                                                    }
                                                >
                                                    <td
                                                        className={`py-1.5 px-2.5 font-medium whitespace-nowrap ${
                                                            row.highlight === 'price'
                                                                ? 'text-blue-300 font-semibold'
                                                                : 'text-slate-300'
                                                        }`}
                                                    >
                                                        {row.label}
                                                    </td>
                                                    {showPrevious && (
                                                        <td className="py-1.5 px-2.5 font-mono text-right text-slate-400">
                                                            {formatMetricNumber(
                                                                row.previous,
                                                                row.format
                                                            )}
                                                        </td>
                                                    )}
                                                    <td
                                                        className={`py-1.5 px-2.5 font-mono font-semibold text-right ${currentDeltaClass(row, showPrevious)}`}
                                                    >
                                                        {formatMetricNumber(
                                                            row.current,
                                                            row.format
                                                        )}
                                                    </td>
                                                </tr>
                                            ))}
                                        </tbody>
                                    </table>
                                )}
                            </td>
                            <td className="py-2.5 px-3 text-slate-300 whitespace-nowrap">
                                {formatCondition(rule.condition)}
                            </td>
                            <td className="py-2.5 px-3 text-right whitespace-nowrap">
                                <span
                                    className={`inline-block px-2.5 py-1 rounded border font-bold font-mono text-[11px] ${
                                        rule.action
                                            ? ROW_DECISION_BADGE_STYLES[rule.action]
                                            : 'bg-slate-800/70 border-slate-700 text-slate-400'
                                    }`}
                                >
                                    {rule.action ?? 'N/A'}
                                </span>
                            </td>
                        </tr>
                    );
                })}
            </tbody>
        </table>
    </div>
);

export interface TradeDecisionCardProps {
    decision: LatestTradeDecision | null;
    currentPrice?: number | null;
    loading?: boolean;
    error?: string | null;
}

export const TradeDecisionCard: React.FC<TradeDecisionCardProps> = ({
    decision,
    currentPrice = null,
    loading = false,
    error = null,
}) => {
    const leftRules = decision
        ? decision.rules.filter((rule) => !SNAPSHOT_RULES.has(rule.ruleName))
        : [];
    const rightRules = decision
        ? decision.rules.filter((rule) => SNAPSHOT_RULES.has(rule.ruleName))
        : [];

    return (
        <div
            data-testid="trade-decision-section"
            className="bg-slate-900/60 border border-slate-800 rounded-lg p-4 shadow-lg backdrop-blur flex flex-col gap-3"
        >
            <div className="flex flex-wrap items-center justify-between gap-3">
                <h2 className="text-base font-bold text-white">Trade Decision</h2>

                {decision && (
                    <span
                        data-testid="trade-decision-date"
                        className="text-xs px-2.5 py-1 rounded-md bg-slate-800/80 border border-slate-700 font-semibold text-slate-300 font-mono"
                    >
                        {formatDisplayDate(decision.date)}
                    </span>
                )}
            </div>

            {loading ? (
                <div className="py-4 text-center text-xs text-slate-400 font-mono animate-pulse">
                    Loading decision...
                </div>
            ) : error ? (
                <div className="py-4 text-center text-xs text-rose-300 font-mono">
                    Decision unavailable
                </div>
            ) : !decision || decision.rules.length === 0 ? (
                <div className="py-4 text-center text-xs text-slate-500 italic">
                    No trade decision rules available.
                </div>
            ) : (
                <div
                    data-testid="trade-decision-rules-grid"
                    className={`grid grid-cols-1 gap-4 items-start ${
                        leftRules.length > 0 && rightRules.length > 0 ? 'xl:grid-cols-2' : ''
                    }`}
                >
                    {leftRules.length > 0 && (
                        <RulesTableBlock
                            rules={leftRules}
                            showPrevious={true}
                            testId="trade-decision-rules-table-left"
                        />
                    )}
                    {rightRules.length > 0 && (
                        <RulesTableBlock
                            rules={rightRules}
                            showPrevious={false}
                            currentPrice={currentPrice}
                            testId="trade-decision-rules-table-right"
                        />
                    )}
                </div>
            )}
        </div>
    );
};

export default TradeDecisionCard;
