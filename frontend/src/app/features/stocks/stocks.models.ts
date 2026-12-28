/** The latest completed trading day of a stock, compared with the day before. */
export interface Quote {
  tradeDate: string;
  open: number;
  high: number;
  low: number;
  close: number;
  /** Absent when only one day of prices is stored. */
  previousClose: number | null;
  change: number | null;
  changePercent: number | null;
  volume: number;
  dataSource: string;
  /** True when the prices are generated sample data, not real market data. */
  sampleData: boolean;
  fetchedAt: string;
}

export interface StockSummary {
  id: number;
  exchange: string;
  symbol: string;
  name: string;
  sector: string | null;
  /** Absent while no prices have been loaded for the stock. */
  quote: Quote | null;
}

export interface StockDetail extends StockSummary {
  isin: string | null;
  series: string | null;
  active: boolean;
  high52Week: number | null;
  low52Week: number | null;
  historyFrom: string | null;
}

export interface Candle {
  /** Trading day, yyyy-MM-dd. */
  date: string;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

export interface PriceHistory {
  exchange: string;
  symbol: string;
  timeframe: string;
  from: string;
  to: string;
  sampleData: boolean;
  /** Oldest first. */
  candles: Candle[];
}

/** The standard indicators of one trading day. A value is null while the history is too short for it. */
export interface IndicatorPoint {
  /** Trading day, yyyy-MM-dd. */
  date: string;
  sma20: number | null;
  sma50: number | null;
  sma200: number | null;
  ema20: number | null;
  ema50: number | null;
  rsi14: number | null;
  macd: number | null;
  macdSignal: number | null;
  macdHistogram: number | null;
  bollingerUpper: number | null;
  bollingerMiddle: number | null;
  bollingerLower: number | null;
  atr14: number | null;
  stochasticK: number | null;
  stochasticD: number | null;
  averageVolume20: number | null;
}

/** The settings the stored indicators were calculated with. */
export interface IndicatorParameters {
  smaShort: number;
  smaMedium: number;
  smaLong: number;
  emaShort: number;
  emaMedium: number;
  rsiPeriod: number;
  macdFast: number;
  macdSlow: number;
  macdSignal: number;
  bollingerPeriod: number;
  bollingerMultiplier: number;
  atrPeriod: number;
  stochasticLookback: number;
  stochasticSmoothing: number;
  stochasticSignal: number;
  volumePeriod: number;
}

export interface IndicatorSeries {
  exchange: string;
  symbol: string;
  timeframe: string;
  from: string;
  to: string;
  sampleData: boolean;
  parameters: IndicatorParameters;
  /** Oldest first. */
  points: IndicatorPoint[];
}

export interface LatestIndicators {
  exchange: string;
  symbol: string;
  timeframe: string;
  sampleData: boolean;
  parameters: IndicatorParameters;
  /** Close and volume of the day the indicators belong to. */
  close: number | null;
  volume: number | null;
  /** Absent while no indicators have been calculated for the stock. */
  indicators: IndicatorPoint | null;
}
