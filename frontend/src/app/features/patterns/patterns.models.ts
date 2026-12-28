/** How a pattern is traditionally read. A reading, not a forecast. */
export type PatternDirection = 'BULLISH' | 'BEARISH' | 'NEUTRAL';

/** One occurrence of a candlestick pattern. */
export interface DetectedPattern {
  /** Code, for example BULLISH_ENGULFING. */
  pattern: string;
  /** Display name, for example "Bullish Engulfing". */
  name: string;
  direction: PatternDirection;
  /** Number of candles the pattern consists of. */
  candles: number;
  /** Day of the first candle, yyyy-MM-dd. */
  startDate: string;
  /** Day of the last candle, when the pattern became known, yyyy-MM-dd. */
  detectedDate: string;
  /** What was observed, with the figures that satisfied the rule. */
  explanation: string;
}

export interface StockPatterns {
  exchange: string;
  symbol: string;
  timeframe: string;
  from: string;
  to: string;
  sampleData: boolean;
  /** Oldest first. */
  patterns: DetectedPattern[];
}

export interface PatternScanItem {
  symbol: string;
  stockName: string;
  sector: string | null;
  sampleData: boolean;
  detection: DetectedPattern;
}

export interface PatternScan {
  exchange: string;
  timeframe: string;
  from: string;
  to: string;
  /** One page, newest first. */
  detections: PatternScanItem[];
}

export interface PatternDefinition {
  pattern: string;
  name: string;
  direction: PatternDirection;
  candles: number;
  /** The rule the detector applies, in words. */
  definition: string;
}

export interface PatternCatalogue {
  trendLookbackDays: number;
  trendMinChangePercent: number;
  patterns: PatternDefinition[];
}
