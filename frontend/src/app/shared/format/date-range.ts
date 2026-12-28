/** Calendar dates as the API exchanges them: yyyy-MM-dd, without a time or a time zone. */

const DISPLAY = new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });

/**
 * The date a number of months before another one. When the earlier month is
 * shorter, the last day of that month is used: 31 May minus 3 months is 28 (or 29) February.
 */
export function monthsBefore(isoDate: string, months: number): string {
  const [year, month, day] = isoDate.split('-').map(Number);
  const firstOfTarget = new Date(Date.UTC(year, month - 1 - months, 1));
  const lastDayOfTarget = new Date(
    Date.UTC(firstOfTarget.getUTCFullYear(), firstOfTarget.getUTCMonth() + 1, 0),
  ).getUTCDate();
  firstOfTarget.setUTCDate(Math.min(day, lastDayOfTarget));
  return firstOfTarget.toISOString().slice(0, 10);
}

/** "2026-06-12" → "12 Jun 2026" */
export function formatDate(isoDate: string | null | undefined): string {
  return isoDate ? DISPLAY.format(new Date(`${isoDate.slice(0, 10)}T00:00:00Z`)) : '\u2014';
}

/** The date a number of days before another one. */
export function daysBefore(isoDate: string, days: number): string {
  const [year, month, day] = isoDate.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1, day - days)).toISOString().slice(0, 10);
}

/** Today's date where the reader is, as yyyy-MM-dd. */
export function todayIso(now: Date = new Date()): string {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}
