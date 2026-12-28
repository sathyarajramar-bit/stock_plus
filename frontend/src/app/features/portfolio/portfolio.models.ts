export type TransactionType = 'BUY' | 'SELL';

export interface PortfolioSummary {
  id: number;
  name: string;
  description?: string | null;
  /** Stocks of which shares are held. */
  openPositions: number;
  investedAmount: number;
  createdAt: string;
  updatedAt: string;
}

export interface PortfolioTotals {
  /** Cost of all shares held, charges of the purchases included. */
  investedAmount: number;
  /** Value of the holdings that have a price. */
  marketValue: number;
  unrealizedPnl: number;
  /** Absent when nothing is valued. */
  unrealizedPnlPercent?: number | null;
  dayChange: number;
  /** Profit or loss of all sales so far, after charges. */
  realizedPnl: number;
  chargesPaid: number;
  holdingsWithoutPrice: number;
}

export interface Holding {
  symbol: string;
  name: string;
  sector?: string | null;
  quantity: number;
  averageCost: number;
  investedAmount: number;
  /** Absent, like the figures after it, when the stock has no stored price. */
  close?: number | null;
  priceDate?: string | null;
  marketValue?: number | null;
  unrealizedPnl?: number | null;
  unrealizedPnlPercent?: number | null;
  dayChange?: number | null;
  allocationPercent?: number | null;
  realizedPnl: number;
}

export interface ClosedPosition {
  symbol: string;
  name: string;
  realizedPnl: number;
  chargesPaid: number;
}

/** A portfolio valued at the latest stored end-of-day prices. */
export interface Portfolio {
  id: number;
  name: string;
  description?: string | null;
  summary: PortfolioTotals;
  /** Largest value first. */
  holdings: Holding[];
  closedPositions: ClosedPosition[];
  transactionCount: number;
  priceDate?: string | null;
  sampleData: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Transaction {
  id: number;
  symbol: string;
  stockName: string;
  type: TransactionType;
  tradeDate: string;
  quantity: number;
  price: number;
  /** quantity × price, before charges. */
  amount: number;
  charges: number;
  note?: string | null;
  createdAt: string;
}

export interface TransactionRequest {
  symbol: string;
  type: TransactionType;
  tradeDate: string;
  quantity: number;
  price: number;
  charges: number;
  note: string;
}

/** The trade form as typed: every field is text until it is checked. */
export interface TradeDraft {
  type: TransactionType;
  symbol: string;
  tradeDate: string;
  quantity: string;
  price: string;
  charges: string;
  note: string;
}

export type TradeField = 'symbol' | 'tradeDate' | 'quantity' | 'price' | 'charges';

export function emptyDraft(today: string): TradeDraft {
  return { type: 'BUY', symbol: '', tradeDate: today, quantity: '', price: '', charges: '', note: '' };
}

const WHOLE = /^\d+$/;
const UP_TO_FOUR_DECIMALS = /^\d{1,9}(\.\d{1,4})?$/;
const UP_TO_TWO_DECIMALS = /^\d{1,12}(\.\d{1,2})?$/;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/**
 * What is wrong with a trade as typed, by field; empty when it can be sent.
 * The same rules as the server's, checked early for quicker feedback.
 *
 * @param today yyyy-MM-dd
 */
export function tradeProblems(draft: TradeDraft, today: string): Partial<Record<TradeField, string>> {
  const problems: Partial<Record<TradeField, string>> = {};
  if (!draft.symbol.trim()) {
    problems.symbol = 'Choose a stock.';
  }
  if (!ISO_DATE.test(draft.tradeDate)) {
    problems.tradeDate = 'Give the day of the trade.';
  } else if (draft.tradeDate > today) {
    problems.tradeDate = 'The day of the trade cannot be in the future.';
  }
  const quantity = draft.quantity.trim();
  if (!WHOLE.test(quantity) || Number(quantity) < 1) {
    problems.quantity = 'Give a whole number of shares, at least 1.';
  } else if (Number(quantity) > 100_000_000) {
    problems.quantity = 'The number of shares is too large.';
  }
  const price = draft.price.trim();
  if (!UP_TO_FOUR_DECIMALS.test(price) || Number(price) <= 0) {
    problems.price = 'Give the price per share, with at most 4 decimals.';
  }
  const charges = draft.charges.trim();
  if (charges !== '' && !UP_TO_TWO_DECIMALS.test(charges)) {
    problems.charges = 'Give the charges as an amount with at most 2 decimals.';
  }
  return problems;
}

/** Call only for a draft without problems. */
export function toRequest(draft: TradeDraft): TransactionRequest {
  return {
    symbol: draft.symbol.trim().toUpperCase(),
    type: draft.type,
    tradeDate: draft.tradeDate,
    quantity: Number(draft.quantity.trim()),
    price: Number(draft.price.trim()),
    charges: draft.charges.trim() === '' ? 0 : Number(draft.charges.trim()),
    note: draft.note.trim(),
  };
}

/** The amount of a trade as typed (quantity × price), or null while either is not a number yet. */
export function draftAmount(draft: TradeDraft): number | null {
  const quantity = Number(draft.quantity.trim());
  const price = Number(draft.price.trim());
  if (draft.quantity.trim() === '' || draft.price.trim() === '' || !isFinite(quantity) || !isFinite(price)) {
    return null;
  }
  return Math.round(quantity * price * 100) / 100;
}
