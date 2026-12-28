export type ExitReason = 'STOP_LOSS' | 'TARGET' | 'TIME' | 'END_OF_DATA';

/** The money and exit rules of a backtest. Percentages are numbers such as 5 for 5%. */
export interface BacktestParameters {
  initialCapital: number;
  maxPositions: number;
  /** Absent for no stop. */
  stopLossPercent?: number | null;
  /** Absent for no target. */
  targetPercent?: number | null;
  maxHoldingDays: number;
  brokeragePercent: number;
  taxesPercent: number;
  slippagePercent: number;
}

export interface BacktestDefaults {
  parameters: BacktestParameters;
  maxYears: number;
  maxSymbols: number;
  maxStoredResults: number;
  /** The earliest and latest day with stored prices. */
  earliestDate?: string | null;
  latestDate?: string | null;
  /** How the simulation trades. */
  rules: string[];
}

export interface BacktestRequest {
  strategyId: number;
  from: string;
  to: string;
  symbols: string[];
  parameters: BacktestParameters;
}

/** A figure that cannot be worked out is absent: a win rate without trades, for example. */
export interface BacktestMetrics {
  totalTrades: number;
  winningTrades: number;
  losingTrades: number;
  winRatePercent?: number | null;
  netPnl: number;
  averagePnl?: number | null;
  averageWin?: number | null;
  averageLoss?: number | null;
  riskReward?: number | null;
  profitFactor?: number | null;
  maxDrawdownPercent: number;
  maxDrawdownAmount: number;
  finalEquity: number;
  totalReturnPercent: number;
  totalCosts: number;
  averageHoldingDays?: number | null;
}

export interface EquityPoint {
  date: string;
  equity: number;
}

/** A simulation on historical data: it does not predict future results. */
export interface Backtest {
  id: number;
  strategyId?: number | null;
  strategyName: string;
  entryRule: string;
  exchange: string;
  from: string;
  to: string;
  /** Empty when all tracked stocks were tested. */
  symbols: string[];
  parameters: BacktestParameters;
  stocksTested: number;
  signals: number;
  signalsNotTaken: number;
  metrics: BacktestMetrics;
  equityCurve: EquityPoint[];
  sampleData: boolean;
  createdAt: string;
}

export interface BacktestSummary {
  id: number;
  strategyName: string;
  from: string;
  to: string;
  totalTrades: number;
  winRatePercent?: number | null;
  netPnl: number;
  totalReturnPercent: number;
  maxDrawdownPercent: number;
  sampleData: boolean;
  createdAt: string;
}

export interface BacktestTrade {
  sequence: number;
  symbol: string;
  stockName: string;
  signalDate: string;
  entryDate: string;
  entryPrice: number;
  exitDate: string;
  exitPrice: number;
  quantity: number;
  exitReason: ExitReason;
  exitReasonLabel: string;
  grossPnl: number;
  costs: number;
  netPnl: number;
  returnPercent: number;
  holdingDays: number;
}

/** The form as typed: every figure is text until it is checked. */
export interface BacktestDraft {
  strategyId: number | null;
  from: string;
  to: string;
  symbols: string;
  initialCapital: string;
  maxPositions: string;
  stopLossPercent: string;
  targetPercent: string;
  maxHoldingDays: string;
  brokeragePercent: string;
  taxesPercent: string;
  slippagePercent: string;
}

export type DraftField = Exclude<keyof BacktestDraft, never>;

const text = (value: number | null | undefined): string => (value === null || value === undefined ? '' : String(value));

/** A form filled with the server's starting values and the longest period that has prices, up to a year. */
export function draftOf(defaults: BacktestDefaults, strategyId: number | null): BacktestDraft {
  const to = defaults.latestDate ?? '';
  let from = defaults.earliestDate ?? '';
  if (to && from) {
    const yearBefore = shiftYears(to, -1);
    if (from < yearBefore) {
      from = yearBefore;
    }
  }
  const p = defaults.parameters;
  return {
    strategyId,
    from,
    to,
    symbols: '',
    initialCapital: text(p.initialCapital),
    maxPositions: text(p.maxPositions),
    stopLossPercent: text(p.stopLossPercent),
    targetPercent: text(p.targetPercent),
    maxHoldingDays: text(p.maxHoldingDays),
    brokeragePercent: text(p.brokeragePercent),
    taxesPercent: text(p.taxesPercent),
    slippagePercent: text(p.slippagePercent),
  };
}

/** A form filled with what an earlier run used, to run it again or change it. */
export function draftFrom(backtest: Backtest): BacktestDraft {
  const p = backtest.parameters;
  return {
    strategyId: backtest.strategyId ?? null,
    from: backtest.from,
    to: backtest.to,
    symbols: backtest.symbols.join(', '),
    initialCapital: text(p.initialCapital),
    maxPositions: text(p.maxPositions),
    stopLossPercent: text(p.stopLossPercent),
    targetPercent: text(p.targetPercent),
    maxHoldingDays: text(p.maxHoldingDays),
    brokeragePercent: text(p.brokeragePercent),
    taxesPercent: text(p.taxesPercent),
    slippagePercent: text(p.slippagePercent),
  };
}

const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;
const NUMBER = /^\d+(\.\d+)?$/;
const WHOLE = /^\d+$/;

/** The symbols typed into the form: separated by commas or spaces, upper case, each once. */
export function parseSymbols(typed: string): string[] {
  const symbols = typed
    .split(/[\s,;]+/)
    .map((symbol) => symbol.trim().toUpperCase())
    .filter((symbol) => symbol !== '');
  return [...new Set(symbols)];
}

/**
 * What is wrong with the form, by field; empty when it can be sent.
 * The same rules as the server's, checked early for quicker feedback.
 *
 * @param today yyyy-MM-dd
 */
export function draftProblems(
  draft: BacktestDraft,
  limits: Pick<BacktestDefaults, 'maxYears' | 'maxSymbols'>,
  today: string,
): Partial<Record<DraftField, string>> {
  const problems: Partial<Record<DraftField, string>> = {};
  if (draft.strategyId === null) {
    problems.strategyId = 'Choose a strategy.';
  }
  if (!ISO_DATE.test(draft.from)) {
    problems.from = 'Give the first day.';
  }
  if (!ISO_DATE.test(draft.to)) {
    problems.to = 'Give the last day.';
  } else if (draft.to > today) {
    problems.to = 'The period cannot end in the future.';
  } else if (ISO_DATE.test(draft.from)) {
    if (draft.from >= draft.to) {
      problems.to = 'The period must end after it starts.';
    } else if (shiftYears(draft.from, limits.maxYears) < draft.to) {
      problems.to = `The period can be at most ${limits.maxYears} years long.`;
    }
  }
  if (parseSymbols(draft.symbols).length > limits.maxSymbols) {
    problems.symbols = `Name at most ${limits.maxSymbols} stocks, or none for all.`;
  }
  const between = (
    field: DraftField,
    label: string,
    min: number,
    max: number,
    options: { optional?: boolean; whole?: boolean } = {},
  ): void => {
    const value = String(draft[field] ?? '').trim();
    if (value === '') {
      if (!options.optional) {
        problems[field] = `Give ${label}.`;
      }
      return;
    }
    const valid = (options.whole ? WHOLE : NUMBER).test(value) && Number(value) >= min && Number(value) <= max;
    if (!valid) {
      problems[field] = `Give ${label} as a ${options.whole ? 'whole ' : ''}number from ${min} to ${max}.`;
    }
  };
  between('initialCapital', 'the initial capital', 10000, 1000000000);
  between('maxPositions', 'the number of positions', 1, 50, { whole: true });
  between('stopLossPercent', 'the stop loss', 0.1, 90, { optional: true });
  between('targetPercent', 'the target', 0.1, 1000, { optional: true });
  between('maxHoldingDays', 'the holding period', 1, 250, { whole: true });
  between('brokeragePercent', 'the brokerage', 0, 5);
  between('taxesPercent', 'the taxes', 0, 5);
  between('slippagePercent', 'the slippage', 0, 5);
  return problems;
}

/** Call only for a draft without problems. */
export function toRequest(draft: BacktestDraft): BacktestRequest {
  const optional = (value: string): number | null => (value.trim() === '' ? null : Number(value.trim()));
  return {
    strategyId: draft.strategyId as number,
    from: draft.from,
    to: draft.to,
    symbols: parseSymbols(draft.symbols),
    parameters: {
      initialCapital: Number(draft.initialCapital.trim()),
      maxPositions: Number(draft.maxPositions.trim()),
      stopLossPercent: optional(draft.stopLossPercent),
      targetPercent: optional(draft.targetPercent),
      maxHoldingDays: Number(draft.maxHoldingDays.trim()),
      brokeragePercent: Number(draft.brokeragePercent.trim()),
      taxesPercent: Number(draft.taxesPercent.trim()),
      slippagePercent: Number(draft.slippagePercent.trim()),
    },
  };
}

/** The way out of positions in words, e.g. "5% stop · 10% target · 20 days at most". */
export function exitRule(parameters: BacktestParameters): string {
  const parts: string[] = [];
  if (parameters.stopLossPercent !== null && parameters.stopLossPercent !== undefined) {
    parts.push(`${parameters.stopLossPercent}% stop`);
  }
  if (parameters.targetPercent !== null && parameters.targetPercent !== undefined) {
    parts.push(`${parameters.targetPercent}% target`);
  }
  parts.push(`${parameters.maxHoldingDays} ${parameters.maxHoldingDays === 1 ? 'day' : 'days'} at most`);
  return parts.join(' · ');
}

/** yyyy-MM-dd moved by whole years; 29 February lands on 28 February. */
function shiftYears(isoDate: string, years: number): string {
  const [year, month, day] = isoDate.split('-').map(Number);
  const target = year + years;
  const leap = (target % 4 === 0 && target % 100 !== 0) || target % 400 === 0;
  const safeDay = month === 2 && day === 29 && !leap ? 28 : day;
  return `${String(target).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(safeDay).padStart(2, '0')}`;
}
