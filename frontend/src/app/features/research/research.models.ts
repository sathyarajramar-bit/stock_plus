import { Classification } from '../scores/scores.models';
import { ScreenNode } from '../screener/screener.models';

/** What a daily research watchlist is made of. */
export interface Strategy {
  id: number;
  name: string;
  description?: string | null;
  /** The conditions in one sentence; absent when the strategy selects by score alone. */
  conditions?: string | null;
  definition?: ScreenNode | null;
  minScore?: number | null;
  maxStocks: number;
  active: boolean;
  systemDefined: boolean;
  updatedAt: string;
}

export interface WatchlistEntry {
  rank: number;
  symbol: string;
  stockName: string;
  sector?: string | null;
  sampleData: boolean;
  close: number;
  score?: number | null;
  classification?: Classification | null;
  classificationLabel?: string | null;
  reasons: string[];
}

export interface ResearchWatchlist {
  strategy: Strategy;
  /** Absent when the strategy has not been analysed yet. */
  tradeDate?: string | null;
  stocksAnalysed: number;
  stocksMeetingConditions: number;
  sampleData: boolean;
  entries: WatchlistEntry[];
}

/** What a strategy's analysis of one day amounted to. */
export interface AnalysisDay {
  tradeDate: string;
  stocksAnalysed: number;
  stocksMeetingConditions: number;
  stocksSelected: number;
}

/** What the analysis stored about one stock under one strategy on one day. */
export interface StockAnalysis {
  tradeDate: string;
  strategyId: number;
  strategyName: string;
  selected: boolean;
  rank?: number | null;
  conditionsMet: boolean;
  missingData: boolean;
  scoreMet: boolean;
  score?: number | null;
  classification?: Classification | null;
  close: number;
  reasons: string[];
}

export type AnalysisStatus = 'RUNNING' | 'SUCCESS' | 'PARTIAL' | 'FAILED';

export interface AnalysisRun {
  id: number;
  tradeDate?: string | null;
  trigger: 'SCHEDULED' | 'AFTER_SYNC' | 'MANUAL';
  triggeredBy: string;
  status: AnalysisStatus;
  strategiesTotal: number;
  strategiesSucceeded: number;
  stocksAnalysed: number;
  stocksSelected: number;
  rowsInserted: number;
  rowsUpdated: number;
  rowsUnchanged: number;
  errorMessage?: string | null;
  startedAt: string;
  finishedAt?: string | null;
}

/** How a strategy picks its stocks, in one sentence. */
export function selectionRule(strategy: Strategy): string {
  const parts: string[] = [];
  if (strategy.conditions) {
    parts.push(`Conditions: ${strategy.conditions}.`);
  }
  if (strategy.minScore !== null && strategy.minScore !== undefined) {
    parts.push(`Research score of at least ${strategy.minScore}.`);
  }
  parts.push(`At most ${strategy.maxStocks} stocks, highest score first.`);
  return parts.join(' ');
}

/** Why a stock is or is not on a strategy's list of a day, in a few words. */
export function outcomeOf(analysis: StockAnalysis): string {
  if (analysis.selected) {
    return `On the list, position ${analysis.rank}`;
  }
  if (!analysis.conditionsMet) {
    return analysis.missingData ? 'Not listed: data missing for a condition' : 'Not listed: conditions not met';
  }
  if (!analysis.scoreMet) {
    return 'Not listed: score too low';
  }
  return 'Not listed: the list was full';
}
