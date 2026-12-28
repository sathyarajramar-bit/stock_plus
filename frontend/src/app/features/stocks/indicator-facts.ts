import { formatPrice, formatVolumeCompact } from '../../shared/format/market-format';
import { LatestIndicators } from './stocks.models';

/** One indicator as shown in the summary: its value and a plain statement of what the value says. */
export interface IndicatorFact {
  label: string;
  value: string;
  note: string;
}

export interface IndicatorGroup {
  title: string;
  facts: IndicatorFact[];
}

const NO_VALUE = '\u2014';
const MINUS = '\u2212';
const TWO_DECIMALS = new Intl.NumberFormat('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

function plain(value: number): string {
  return TWO_DECIMALS.format(value).replace('-', MINUS);
}

/**
 * Describes the latest indicators in words. The notes state where a value
 * stands (above or below an average, inside or outside a conventional range)
 * and nothing more: they are observations about past prices, not advice.
 */
export function describeIndicators(latest: LatestIndicators): IndicatorGroup[] {
  const point = latest.indicators;
  if (!point) {
    return [];
  }
  const close = latest.close;
  const parameters = latest.parameters;

  const average = (label: string, value: number | null, days: number): IndicatorFact => {
    if (value === null) {
      return { label, value: NO_VALUE, note: `Needs ${days} trading days of history` };
    }
    return { label, value: formatPrice(value), note: close === null ? '' : comparedWith(close, value) };
  };

  const trend: IndicatorFact[] = [
    average(`SMA ${parameters.smaShort}`, point.sma20, parameters.smaShort),
    average(`SMA ${parameters.smaMedium}`, point.sma50, parameters.smaMedium),
    average(`SMA ${parameters.smaLong}`, point.sma200, parameters.smaLong),
    average(`EMA ${parameters.emaShort}`, point.ema20, parameters.emaShort),
    average(`EMA ${parameters.emaMedium}`, point.ema50, parameters.emaMedium),
  ];

  const momentum: IndicatorFact[] = [
    {
      label: `RSI ${parameters.rsiPeriod}`,
      value: point.rsi14 === null ? NO_VALUE : plain(point.rsi14),
      note: point.rsi14 === null ? notEnoughHistory() : zone(point.rsi14, 70, 30),
    },
    {
      label: `MACD ${parameters.macdFast}, ${parameters.macdSlow}, ${parameters.macdSignal}`,
      value: point.macd === null ? NO_VALUE : plain(point.macd),
      note:
        point.macd === null || point.macdSignal === null
          ? notEnoughHistory()
          : `${position(point.macd, point.macdSignal)} its signal line (${plain(point.macdSignal)})`,
    },
    {
      label: `Stochastic %K ${parameters.stochasticLookback}, ${parameters.stochasticSmoothing}`,
      value: point.stochasticK === null ? NO_VALUE : plain(point.stochasticK),
      note:
        point.stochasticK === null
          ? notEnoughHistory()
          : `${zone(point.stochasticK, 80, 20)}${point.stochasticD === null ? '' : `; %D ${plain(point.stochasticD)}`}`,
    },
  ];

  const volatility: IndicatorFact[] = [
    {
      label: `ATR ${parameters.atrPeriod}`,
      value: point.atr14 === null ? NO_VALUE : formatPrice(point.atr14),
      note:
        point.atr14 === null
          ? notEnoughHistory()
          : close
            ? `Typical daily range, ${plain((point.atr14 / close) * 100)}% of the close`
            : 'Typical daily range',
    },
    {
      label: `Bollinger Bands ${parameters.bollingerPeriod}, ${parameters.bollingerMultiplier}`,
      value:
        point.bollingerLower === null || point.bollingerUpper === null
          ? NO_VALUE
          : `${formatPrice(point.bollingerLower)} to ${formatPrice(point.bollingerUpper)}`,
      note:
        point.bollingerLower === null || point.bollingerUpper === null
          ? notEnoughHistory()
          : close === null
            ? ''
            : withinBands(close, point.bollingerLower, point.bollingerUpper),
    },
  ];

  const volume: IndicatorFact[] = [
    {
      label: `Average volume, ${parameters.volumePeriod} days`,
      value: point.averageVolume20 === null ? NO_VALUE : formatVolumeCompact(point.averageVolume20),
      note:
        point.averageVolume20 === null
          ? notEnoughHistory()
          : latest.volume === null || point.averageVolume20 === 0
            ? ''
            : `Latest volume ${formatVolumeCompact(latest.volume)}, ${plain(latest.volume / point.averageVolume20)} times the average`,
    },
  ];

  return [
    { title: 'Trend', facts: trend },
    { title: 'Momentum', facts: momentum },
    { title: 'Volatility', facts: volatility },
    { title: 'Volume', facts: volume },
  ];
}

function notEnoughHistory(): string {
  return 'Not enough history yet';
}

function comparedWith(close: number, average: number): string {
  if (average === 0 || close === average) {
    return 'Close equals the average';
  }
  const percent = Math.abs((close - average) / average) * 100;
  return `Close is ${plain(percent)}% ${close > average ? 'above' : 'below'}`;
}

function position(value: number, reference: number): string {
  if (value === reference) {
    return 'Equal to';
  }
  return value > reference ? 'Above' : 'Below';
}

function zone(value: number, upper: number, lower: number): string {
  if (value >= upper) {
    return `At or above ${upper}, the range conventionally called overbought`;
  }
  if (value <= lower) {
    return `At or below ${lower}, the range conventionally called oversold`;
  }
  return `Between ${lower} and ${upper}`;
}

function withinBands(close: number, lower: number, upper: number): string {
  if (close > upper) {
    return 'Close is above the upper band';
  }
  if (close < lower) {
    return 'Close is below the lower band';
  }
  return 'Close is inside the bands';
}
