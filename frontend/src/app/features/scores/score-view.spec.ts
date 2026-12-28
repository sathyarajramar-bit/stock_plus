import { describe, expect, it } from 'vitest';
import {
  classificationRanges,
  classificationView,
  draftOf,
  draftProblems,
  formatScore,
  toRequest,
  weightShare,
} from './score-view';
import { ScoringProfile } from './scores.models';

const PROFILE: ScoringProfile = {
  name: 'Default',
  components: [
    { component: 'RSI', label: 'RSI', description: 'd', rule: 'r', weight: 15 },
    { component: 'MACD', label: 'MACD', description: 'd', rule: 'r', weight: 15 },
    { component: 'EMA_TREND', label: 'EMA trend', description: 'd', rule: 'r', weight: 20 },
    { component: 'VOLUME', label: 'Volume confirmation', description: 'd', rule: 'r', weight: 10 },
    { component: 'PATTERN', label: 'Candlestick patterns', description: 'd', rule: 'r', weight: 10 },
    { component: 'BREAKOUT', label: 'Breakout', description: 'd', rule: 'r', weight: 15 },
    { component: 'RISK_REWARD', label: 'Risk/reward', description: 'd', rule: 'r', weight: 15 },
  ],
  classifications: [
    { classification: 'STRONG_CANDIDATE', label: 'Strong Candidate', minScore: 75 },
    { classification: 'POTENTIAL_CANDIDATE', label: 'Potential Candidate', minScore: 60 },
    { classification: 'NEUTRAL', label: 'Neutral', minScore: 40 },
    { classification: 'WEAK_CANDIDATE', label: 'Weak Candidate', minScore: 0 },
  ],
  minCoveragePercent: 50,
  updatedAt: '2026-06-12T10:00:00Z',
};

describe('score view', () => {
  it('names every classification', () => {
    expect(classificationView('STRONG_CANDIDATE').label).toBe('Strong Candidate');
    expect(classificationView('WEAK_CANDIDATE').label).toBe('Weak Candidate');
  });

  it('shows a score with two decimals and a dash when there is none', () => {
    expect(formatScore(62.4)).toBe('62.40');
    expect(formatScore(100)).toBe('100.00');
    expect(formatScore(null)).toBe('–');
    expect(formatScore(undefined)).toBe('–');
  });

  it('states the score range of each classification', () => {
    expect(classificationRanges(PROFILE)).toEqual([
      { label: 'Strong Candidate', range: '75 to 100' },
      { label: 'Potential Candidate', range: '60 to under 75' },
      { label: 'Neutral', range: '40 to under 60' },
      { label: 'Weak Candidate', range: '0 to under 40' },
    ]);
  });

  it('turns a profile into a draft and back into the request', () => {
    const draft = draftOf(PROFILE);

    expect(draft.weights.EMA_TREND).toBe('20');
    expect(draft.strongMin).toBe('75');
    expect(draftProblems(draft)).toEqual([]);
    expect(toRequest({ ...draft, weights: { ...draft.weights, RSI: ' 30 ' } })).toEqual({
      weights: { RSI: 30, MACD: 15, EMA_TREND: 20, VOLUME: 10, PATTERN: 10, BREAKOUT: 15, RISK_REWARD: 15 },
      strongMin: 75,
      potentialMin: 60,
      neutralMin: 40,
    });
  });

  it('refuses weights that are not whole numbers from 0 to 100', () => {
    const draft = draftOf(PROFILE);
    for (const bad of ['', 'abc', '-1', '101', '1.5']) {
      expect(draftProblems({ ...draft, weights: { ...draft.weights, MACD: bad } })).toEqual([
        'Every weight must be a whole number from 0 to 100.',
      ]);
    }
  });

  it('refuses a profile in which nothing counts', () => {
    const draft = draftOf(PROFILE);
    const none = Object.fromEntries(Object.keys(draft.weights).map((key) => [key, '0'])) as typeof draft.weights;

    expect(draftProblems({ ...draft, weights: none })).toEqual(['At least one component needs a weight above 0.']);
  });

  it('refuses thresholds that do not rise', () => {
    const draft = draftOf(PROFILE);

    expect(draftProblems({ ...draft, potentialMin: '80' })).toEqual([
      'The thresholds must rise from Neutral to Potential Candidate to Strong Candidate.',
    ]);
    expect(draftProblems({ ...draft, neutralMin: '0' })).toEqual([
      'Every threshold must be a whole number from 1 to 100.',
    ]);
  });

  it('works out the share of a weight in the total', () => {
    const draft = draftOf(PROFILE);

    expect(weightShare(draft, 'EMA_TREND')).toBe(20);
    expect(weightShare({ ...draft, weights: { ...draft.weights, EMA_TREND: '120' } }, 'RSI')).toBeNull();
    const half = { ...draft, weights: { ...draft.weights, EMA_TREND: '100' } };
    expect(weightShare(half, 'EMA_TREND')).toBe(56);
  });
});
