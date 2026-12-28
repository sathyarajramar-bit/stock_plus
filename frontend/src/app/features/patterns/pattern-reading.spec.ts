import { describe, expect, it } from 'vitest';
import { readingOf, spansSeveralDays } from './pattern-reading';
import { PatternDirection } from './patterns.models';

describe('readingOf', () => {
  it('gives each reading its own word and its own icon', () => {
    const readings = (['BULLISH', 'BEARISH', 'NEUTRAL'] as PatternDirection[]).map(readingOf);

    expect(readings.map((reading) => reading.label)).toEqual(['Bullish', 'Bearish', 'Neutral']);
    expect(new Set(readings.map((reading) => reading.icon)).size).toBe(3);
  });

  it('shows an unknown reading as neutral rather than as a direction', () => {
    expect(readingOf('SIDEWAYS' as PatternDirection).label).toBe('Neutral');
  });
});

describe('spansSeveralDays', () => {
  it('is false for a one-candle pattern and true otherwise', () => {
    expect(spansSeveralDays('2026-06-12', '2026-06-12')).toBe(false);
    expect(spansSeveralDays('2026-06-10', '2026-06-12')).toBe(true);
  });
});
