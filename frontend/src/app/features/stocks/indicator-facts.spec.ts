import { describe, expect, it } from 'vitest';
import { describeIndicators } from './indicator-facts';
import { IndicatorPoint, LatestIndicators } from './stocks.models';

const PARAMETERS = {
  smaShort: 20,
  smaMedium: 50,
  smaLong: 200,
  emaShort: 20,
  emaMedium: 50,
  rsiPeriod: 14,
  macdFast: 12,
  macdSlow: 26,
  macdSignal: 9,
  bollingerPeriod: 20,
  bollingerMultiplier: 2,
  atrPeriod: 14,
  stochasticLookback: 14,
  stochasticSmoothing: 3,
  stochasticSignal: 3,
  volumePeriod: 20,
};

const POINT: IndicatorPoint = {
  date: '2026-06-12',
  sma20: 1000,
  sma50: 1100,
  sma200: null,
  ema20: 1050,
  ema50: 1050,
  rsi14: 72.5,
  macd: 4.2,
  macdSignal: 5.1,
  macdHistogram: -0.9,
  bollingerUpper: 1040,
  bollingerMiddle: 1000,
  bollingerLower: 960,
  atr14: 21,
  stochasticK: 15,
  stochasticD: 18.5,
  averageVolume20: 1_000_000,
};

function latest(overrides: Partial<IndicatorPoint> = {}, close: number | null = 1050, volume: number | null = 1_500_000): LatestIndicators {
  return {
    exchange: 'NSE',
    symbol: 'INFY',
    timeframe: 'DAILY',
    sampleData: true,
    parameters: PARAMETERS,
    close,
    volume,
    indicators: { ...POINT, ...overrides },
  };
}

function fact(groups: ReturnType<typeof describeIndicators>, label: string) {
  const found = groups.flatMap((group) => group.facts).find((f) => f.label === label);
  if (!found) {
    throw new Error(`No fact labelled ${label}`);
  }
  return found;
}

describe('describeIndicators', () => {
  it('groups the indicators by what they measure', () => {
    expect(describeIndicators(latest()).map((group) => group.title)).toEqual(['Trend', 'Momentum', 'Volatility', 'Volume']);
  });

  it('says how far the close is from each average', () => {
    const groups = describeIndicators(latest());

    expect(fact(groups, 'SMA 20')).toEqual({ label: 'SMA 20', value: '1,000.00', note: 'Close is 5.00% above' });
    expect(fact(groups, 'SMA 50').note).toBe('Close is 4.55% below');
    expect(fact(groups, 'EMA 20').note).toBe('Close equals the average');
  });

  it('explains a missing value instead of showing a number', () => {
    expect(fact(describeIndicators(latest()), 'SMA 200')).toEqual({
      label: 'SMA 200',
      value: '—',
      note: 'Needs 200 trading days of history',
    });
    expect(fact(describeIndicators(latest({ rsi14: null })), 'RSI 14').note).toBe('Not enough history yet');
  });

  it('names the conventional ranges of RSI and Stochastic without advising anything', () => {
    const groups = describeIndicators(latest());

    expect(fact(groups, 'RSI 14').note).toBe('At or above 70, the range conventionally called overbought');
    expect(fact(groups, 'Stochastic %K 14, 3').note).toBe(
      'At or below 20, the range conventionally called oversold; %D 18.50',
    );
    expect(fact(describeIndicators(latest({ rsi14: 55 })), 'RSI 14').note).toBe('Between 30 and 70');

    const everything = JSON.stringify(groups).toLowerCase();
    for (const word of ['buy', 'sell', 'should', 'will ', 'expect']) {
      expect(everything).not.toContain(word);
    }
  });

  it('compares MACD with its signal line', () => {
    expect(fact(describeIndicators(latest()), 'MACD 12, 26, 9')).toEqual({
      label: 'MACD 12, 26, 9',
      value: '4.20',
      note: 'Below its signal line (5.10)',
    });
    expect(fact(describeIndicators(latest({ macd: -1.5, macdSignal: -2 })), 'MACD 12, 26, 9')).toEqual({
      label: 'MACD 12, 26, 9',
      value: '−1.50',
      note: 'Above its signal line (−2.00)',
    });
  });

  it('puts ATR in relation to the close and places the close against the bands', () => {
    const groups = describeIndicators(latest());

    expect(fact(groups, 'ATR 14').note).toBe('Typical daily range, 2.00% of the close');
    expect(fact(groups, 'Bollinger Bands 20, 2')).toEqual({
      label: 'Bollinger Bands 20, 2',
      value: '960.00 to 1,040.00',
      note: 'Close is above the upper band',
    });
    expect(fact(describeIndicators(latest({}, 1000)), 'Bollinger Bands 20, 2').note).toBe('Close is inside the bands');
    expect(fact(describeIndicators(latest({}, 900)), 'Bollinger Bands 20, 2').note).toBe('Close is below the lower band');
  });

  it('compares the latest volume with its average', () => {
    expect(fact(describeIndicators(latest()), 'Average volume, 20 days')).toEqual({
      label: 'Average volume, 20 days',
      value: '10.00 L',
      note: 'Latest volume 15.00 L, 1.50 times the average',
    });
  });

  it('gives nothing when no indicators have been calculated', () => {
    expect(describeIndicators({ ...latest(), indicators: null })).toEqual([]);
  });
});
