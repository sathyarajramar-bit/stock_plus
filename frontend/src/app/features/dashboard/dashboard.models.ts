import { Classification } from '../scores/scores.models';

export interface Breadth {
  advancing: number;
  declining: number;
  unchanged: number;
  /** Stocks without an earlier candle to compare with. */
  withoutChange: number;
}

export interface Mover {
  symbol: string;
  name: string;
  sector?: string | null;
  close: number;
  change?: number | null;
  changePercent?: number | null;
  volume: number;
}

export interface SectorMove {
  sector: string;
  stocks: number;
  advancing: number;
  declining: number;
  averageChangePercent: number;
}

export interface TopScore {
  symbol: string;
  stockName: string;
  score: number;
  classification: Classification;
  classificationLabel: string;
}

export interface WatchlistSummary {
  strategyId: number;
  strategyName: string;
  tradeDate?: string | null;
  stocksSelected: number;
  symbols: string[];
}

export interface RunStatus {
  status: string;
  startedAt: string;
  finishedAt?: string | null;
}

/** The latest trading day at a glance, worked out from the stocks StockPulse tracks. */
export interface Dashboard {
  exchange: string;
  /** Absent when no prices are stored. */
  tradeDate?: string | null;
  sampleData: boolean;
  stocksTracked: number;
  breadth: Breadth;
  gainers: Mover[];
  losers: Mover[];
  mostActive: Mover[];
  sectors: SectorMove[];
  scores: {
    tradeDate?: string | null;
    stocksByClassification: Record<Classification, number>;
    top: TopScore[];
  };
  patterns: { bullish: number; bearish: number; neutral: number };
  watchlists: WatchlistSummary[];
  dataStatus: { lastSync?: RunStatus | null; lastAnalysis?: RunStatus | null };
}

/** A sector's bar in the chart: which side of zero it is on and how long it is. */
export interface SectorBar extends SectorMove {
  side: 'up' | 'down' | 'flat';
  /** Length as a percentage of the longest bar; 0 for a sector that did not move. */
  length: number;
  tooltip: string;
}

/** Scales the sector bars to the largest move of the day, so the longest bar fills its half of the chart. */
export function sectorBars(sectors: SectorMove[]): SectorBar[] {
  const largest = Math.max(0, ...sectors.map((sector) => Math.abs(sector.averageChangePercent)));
  return sectors.map((sector) => {
    const value = sector.averageChangePercent;
    const unchanged = sector.stocks - sector.advancing - sector.declining;
    const parts = [`${sector.advancing} up`, `${sector.declining} down`];
    if (unchanged > 0) {
      parts.push(`${unchanged} unchanged`);
    }
    return {
      ...sector,
      side: value > 0 ? 'up' : value < 0 ? 'down' : 'flat',
      length: largest === 0 ? 0 : Math.round((Math.abs(value) / largest) * 1000) / 10,
      tooltip: `${sector.sector}: average of ${sector.stocks} ${sector.stocks === 1 ? 'stock' : 'stocks'} (${parts.join(', ')})`,
    };
  });
}

/** The share of each part of the breadth in percent, for the bar; all 0 when nothing moved or is known. */
export function breadthShares(breadth: Breadth): { advancing: number; unchanged: number; declining: number } {
  const total = breadth.advancing + breadth.declining + breadth.unchanged;
  if (total === 0) {
    return { advancing: 0, unchanged: 0, declining: 0 };
  }
  return {
    advancing: (breadth.advancing / total) * 100,
    unchanged: (breadth.unchanged / total) * 100,
    declining: (breadth.declining / total) * 100,
  };
}
