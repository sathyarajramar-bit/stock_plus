import { Classification } from '../scores/scores.models';
import { Quote } from '../stocks/stocks.models';

export interface WatchlistSummary {
  id: number;
  name: string;
  description?: string | null;
  stockCount: number;
  /** Present only when the list was asked about one stock. */
  containsSymbol?: boolean;
  createdAt: string;
  updatedAt: string;
}

/** A stock's most recent research score: a research classification, not a recommendation. */
export interface ScoreBrief {
  score: number;
  classification: Classification;
  classificationLabel: string;
  tradeDate: string;
}

export interface WatchlistStock {
  symbol: string;
  name: string;
  sector?: string | null;
  note?: string | null;
  addedAt: string;
  quote?: Quote | null;
  score?: ScoreBrief | null;
}

export interface Watchlist {
  id: number;
  name: string;
  description?: string | null;
  /** In the order the stocks were added. */
  stocks: WatchlistStock[];
  sampleData: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface WatchlistDraft {
  name: string;
  description: string;
}
