export type Classification = 'STRONG_CANDIDATE' | 'POTENTIAL_CANDIDATE' | 'NEUTRAL' | 'WEAK_CANDIDATE';

export type ScoreComponentCode =
  | 'RSI'
  | 'MACD'
  | 'EMA_TREND'
  | 'VOLUME'
  | 'PATTERN'
  | 'BREAKOUT'
  | 'RISK_REWARD';

/** What one component of a score found. */
export interface ScoreComponent {
  component: ScoreComponentCode;
  label: string;
  /** 0 to 100; absent when the component could not be rated for lack of data. */
  points?: number | null;
  weight: number;
  explanation: string;
}

/** The latest score of a stock. Day, score and classification are absent when it has none. */
export interface StockScore {
  exchange: string;
  symbol: string;
  tradeDate?: string | null;
  score?: number | null;
  classification?: Classification | null;
  classificationLabel?: string | null;
  coveragePercent?: number | null;
  sampleData: boolean;
  components: ScoreComponent[];
}

export interface ScoreRankingItem {
  symbol: string;
  stockName: string;
  sector?: string | null;
  sampleData: boolean;
  score: number;
  classification: Classification;
  classificationLabel: string;
  coveragePercent: number;
  components: ScoreComponent[];
}

export interface ScoreRanking {
  exchange: string;
  timeframe: string;
  /** Absent when nothing is scored yet. */
  tradeDate?: string | null;
  stocksByClassification: Record<Classification, number>;
  scores: ScoreRankingItem[];
}

export interface ComponentWeight {
  component: ScoreComponentCode;
  label: string;
  description: string;
  rule: string;
  weight: number;
}

export interface ClassificationRange {
  classification: Classification;
  label: string;
  minScore: number;
}

/** How scores are calculated. */
export interface ScoringProfile {
  name: string;
  components: ComponentWeight[];
  classifications: ClassificationRange[];
  minCoveragePercent: number;
  updatedAt: string;
}

export interface ScoringProfileRequest {
  weights: Record<ScoreComponentCode, number>;
  strongMin: number;
  potentialMin: number;
  neutralMin: number;
}

export interface ScoreRun {
  stocksTotal: number;
  stocksSucceeded: number;
  stocksFailed: number;
  rowsInserted: number;
  rowsUpdated: number;
  rowsDeleted: number;
  durationMillis: number;
  errors: string[];
}

export interface ScoringProfileUpdate {
  profile: ScoringProfile;
  recalculation: ScoreRun;
}
