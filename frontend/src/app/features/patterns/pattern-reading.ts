import { PatternDirection } from './patterns.models';

/** How a pattern's traditional reading is shown: a word and an icon, never a colour alone. */
export interface Reading {
  label: string;
  icon: string;
}

const READINGS: Record<PatternDirection, Reading> = {
  BULLISH: { label: 'Bullish', icon: 'arrow_upward' },
  BEARISH: { label: 'Bearish', icon: 'arrow_downward' },
  NEUTRAL: { label: 'Neutral', icon: 'remove' },
};

export function readingOf(direction: PatternDirection): Reading {
  return READINGS[direction] ?? READINGS.NEUTRAL;
}

/** True for a pattern of two or three candles, whose first day is worth showing as well. */
export function spansSeveralDays(startDate: string, detectedDate: string): boolean {
  return startDate !== detectedDate;
}
