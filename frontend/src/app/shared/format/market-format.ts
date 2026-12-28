/**
 * Number formats for market figures, in Indian conventions: rupees with the
 * lakh/crore digit grouping, and large volumes abbreviated in lakh and crore.
 */

const LOCALE = 'en-IN';
const MINUS = '\u2212';
const NO_VALUE = '\u2014';

const price = new Intl.NumberFormat(LOCALE, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const rupees = new Intl.NumberFormat(LOCALE, {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});
const whole = new Intl.NumberFormat(LOCALE, { maximumFractionDigits: 0 });
const compact = new Intl.NumberFormat(LOCALE, { minimumFractionDigits: 2, maximumFractionDigits: 2 });

const LAKH = 100_000;
const CRORE = 10_000_000;

type Optional = number | null | undefined;

function missing(value: Optional): value is null | undefined {
  return value === null || value === undefined || !Number.isFinite(value);
}

/** 1234.5 → "1,234.50" */
export function formatPrice(value: Optional): string {
  return missing(value) ? NO_VALUE : price.format(value);
}

/** 1234.5 → "₹1,234.50" */
export function formatRupees(value: Optional): string {
  return missing(value) ? NO_VALUE : rupees.format(value);
}

/** 12.3 → "+12.30", -12.3 → "−12.30", 0 → "0.00". The sign carries the direction, not colour alone. */
export function formatChange(value: Optional): string {
  if (missing(value)) {
    return NO_VALUE;
  }
  return sign(value) + price.format(Math.abs(value));
}

/** 1.234 → "+1.23%" */
export function formatChangePercent(value: Optional): string {
  if (missing(value)) {
    return NO_VALUE;
  }
  return `${sign(value)}${price.format(Math.abs(value))}%`;
}

/** 1234567 → "12,34,567" */
export function formatVolume(value: Optional): string {
  return missing(value) ? NO_VALUE : whole.format(value);
}

/** 1234567 → "12.35 L", 123456789 → "12.35 Cr"; below a lakh the number is shown in full. */
export function formatVolumeCompact(value: Optional): string {
  if (missing(value)) {
    return NO_VALUE;
  }
  if (Math.abs(value) >= CRORE) {
    return `${compact.format(value / CRORE)} Cr`;
  }
  if (Math.abs(value) >= LAKH) {
    return `${compact.format(value / LAKH)} L`;
  }
  return whole.format(value);
}

export type Direction = 'up' | 'down' | 'flat';

export function direction(value: Optional): Direction {
  if (missing(value) || value === 0) {
    return 'flat';
  }
  return value > 0 ? 'up' : 'down';
}

function sign(value: number): string {
  if (value > 0) {
    return '+';
  }
  return value < 0 ? MINUS : '';
}
