import { PatternDirection } from '../patterns/patterns.models';

export type GroupMatch = 'ALL' | 'ANY';
export type ScreenNodeType = 'GROUP' | 'COMPARE' | 'PATTERN';

/**
 * One part of a screen as the API sends and accepts it. `type` says which of
 * the other properties apply.
 */
export interface ScreenNode {
  type: ScreenNodeType;
  /** GROUP */
  match?: GroupMatch;
  children?: ScreenNode[];
  /** COMPARE: left side, operator, and either a number or another field. */
  field?: string;
  operator?: string;
  value?: number;
  compareTo?: string;
  multiplier?: number;
  /** PATTERN: one pattern or any pattern with a reading, and how far back to look. */
  pattern?: string;
  direction?: PatternDirection;
  withinDays?: number;
}

export interface FieldInfo {
  field: string;
  label: string;
  /** Two fields can be compared with each other only when their families are equal. */
  family: string;
  description: string;
}

export interface OperatorInfo {
  operator: string;
  /** For example "is above". */
  phrase: string;
  /** True when the operator compares the screened day with the trading day before it. */
  cross: boolean;
}

export interface PatternInfo {
  pattern: string;
  name: string;
  direction: PatternDirection;
}

export interface ScreenLimits {
  maxConditions: number;
  maxGroupDepth: number;
  maxPatternDays: number;
  maxMultiplier: number;
  maxSavedScreens: number;
}

export interface ScreenExample {
  name: string;
  description: string;
  definition: ScreenNode;
}

export interface ScreenCatalogue {
  fields: FieldInfo[];
  operators: OperatorInfo[];
  patterns: PatternInfo[];
  limits: ScreenLimits;
  examples: ScreenExample[];
}

export interface ScreenRunRequest {
  definition: ScreenNode;
  /** yyyy-MM-dd; the latest trading day up to it is screened. Today when left out. */
  asOf?: string;
  sectors?: string[];
  sortBy?: string;
  descending?: boolean;
}

export interface ScreenMatch {
  symbol: string;
  stockName: string;
  sector: string | null;
  sampleData: boolean;
  close: number;
  changePercent: number | null;
  volume: number;
  /** The screened day's value of each field the screen uses, by field code. */
  values: Record<string, number>;
  /** What was found for each condition the stock meets. */
  reasons: string[];
}

export interface ScreenRun {
  exchange: string;
  timeframe: string;
  /** The trading day that was screened; absent when no prices are stored. */
  tradeDate?: string;
  sampleData: boolean;
  /** The screen in words. */
  summary: string;
  stocksScreened: number;
  stocksMatched: number;
  stocksWithoutCurrentData: number;
  stocksMissingData: number;
  /** One page of the matching stocks. */
  matches: ScreenMatch[];
}

export interface SavedScreen {
  id: number;
  name: string;
  description?: string;
  summary: string;
  definition: ScreenNode;
  createdAt: string;
  updatedAt: string;
}

export interface SaveScreenRequest {
  name: string;
  description?: string;
  definition: ScreenNode;
}
