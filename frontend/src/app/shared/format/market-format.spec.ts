import { describe, expect, it } from 'vitest';
import {
  direction,
  formatChange,
  formatChangePercent,
  formatPrice,
  formatRupees,
  formatVolume,
  formatVolumeCompact,
} from './market-format';

describe('market formats', () => {
  it('shows prices with two decimals and Indian digit grouping', () => {
    expect(formatPrice(1234.5)).toBe('1,234.50');
    expect(formatPrice(1234567.891)).toBe('12,34,567.89');
    expect(formatRupees(1530.5)).toBe('₹1,530.50');
  });

  it('gives every change an explicit sign, so direction does not depend on colour', () => {
    expect(formatChange(12.3)).toBe('+12.30');
    expect(formatChange(-12.3)).toBe('−12.30');
    expect(formatChange(0)).toBe('0.00');
    expect(formatChangePercent(1.234)).toBe('+1.23%');
    expect(formatChangePercent(-0.5)).toBe('−0.50%');
  });

  it('abbreviates large volumes in lakh and crore', () => {
    expect(formatVolumeCompact(99_999)).toBe('99,999');
    expect(formatVolumeCompact(1_234_567)).toBe('12.35 L');
    expect(formatVolumeCompact(123_456_789)).toBe('12.35 Cr');
    expect(formatVolume(1_234_567)).toBe('12,34,567');
  });

  it('shows a dash where there is no value', () => {
    for (const format of [formatPrice, formatRupees, formatChange, formatChangePercent, formatVolume, formatVolumeCompact]) {
      expect(format(null)).toBe('—');
      expect(format(undefined)).toBe('—');
      expect(format(Number.NaN)).toBe('—');
    }
  });

  it('classifies the direction of a change', () => {
    expect(direction(0.01)).toBe('up');
    expect(direction(-0.01)).toBe('down');
    expect(direction(0)).toBe('flat');
    expect(direction(null)).toBe('flat');
  });
});
