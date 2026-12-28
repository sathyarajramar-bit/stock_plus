import { describe, expect, it } from 'vitest';
import { daysBefore, formatDate, monthsBefore, todayIso } from './date-range';

describe('monthsBefore', () => {
  it('goes back whole months and keeps the day', () => {
    expect(monthsBefore('2026-06-12', 1)).toBe('2026-05-12');
    expect(monthsBefore('2026-06-12', 6)).toBe('2025-12-12');
    expect(monthsBefore('2026-06-12', 24)).toBe('2024-06-12');
  });

  it('uses the last day of a shorter month', () => {
    expect(monthsBefore('2026-05-31', 3)).toBe('2026-02-28');
    expect(monthsBefore('2024-05-31', 3)).toBe('2024-02-29');
    expect(monthsBefore('2026-03-31', 1)).toBe('2026-02-28');
  });

  it('crosses the year boundary', () => {
    expect(monthsBefore('2026-01-15', 1)).toBe('2025-12-15');
    expect(monthsBefore('2026-02-28', 12)).toBe('2025-02-28');
  });
});

describe('formatDate', () => {
  it('shows a calendar date without shifting it by the time zone', () => {
    expect(formatDate('2026-06-12')).toBe('12 Jun 2026');
    expect(formatDate('2026-01-01')).toBe('1 Jan 2026');
  });

  it('shows a dash where there is no date', () => {
    expect(formatDate(null)).toBe('—');
    expect(formatDate(undefined)).toBe('—');
  });
});

describe('daysBefore', () => {
  it('goes back within a month and across months and years', () => {
    expect(daysBefore('2026-06-12', 6)).toBe('2026-06-06');
    expect(daysBefore('2026-03-02', 3)).toBe('2026-02-27');
    expect(daysBefore('2026-01-03', 6)).toBe('2025-12-28');
    expect(daysBefore('2026-06-12', 0)).toBe('2026-06-12');
  });
});

describe('todayIso', () => {
  it('gives the reader\'s calendar date, not the UTC one', () => {
    expect(todayIso(new Date(2026, 0, 5, 0, 30))).toBe('2026-01-05');
    expect(todayIso(new Date(2026, 11, 31, 23, 30))).toBe('2026-12-31');
  });
});
