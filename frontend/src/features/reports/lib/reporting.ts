import type { DatePreset } from '../types';
import { today } from '../../../shared/lib/dates';

export function minor(value: string) {
  const match = /^(-?)(\d+)\.(\d{2})$/.exec(String(value));
  if (!match) throw new Error('Expected an exact decimal with two places.');
  return (match[1] ? -1n : 1n) * (BigInt(match[2]) * 100n + BigInt(match[3]));
}
export function barWidth(value: string, maximum: string) {
  const amount = minor(value),
    max = minor(maximum);
  return max > 0n && amount > 0n
    ? Number((amount * 10000n) / max > 10000n ? 10000n : (amount * 10000n) / max) / 100
    : 0;
}
export function sumMoney(values: string[]) {
  const amount = values.reduce((sum, value) => sum + minor(value), 0n),
    absolute = amount < 0n ? -amount : amount;
  return `${amount < 0n ? '-' : ''}${absolute / 100n}.${String(absolute % 100n).padStart(2, '0')}`;
}
function iso(date: Date) {
  return date.toISOString().slice(0, 10);
}
export function dateRange(preset: DatePreset, current = today()) {
  const date = new Date(`${current}T12:00:00Z`),
    year = date.getUTCFullYear(),
    month = date.getUTCMonth();
  if (preset === 'month')
    return {
      from: iso(new Date(Date.UTC(year, month, 1))),
      to: iso(new Date(Date.UTC(year, month + 1, 0))),
    };
  if (preset === 'previous')
    return {
      from: iso(new Date(Date.UTC(year, month - 1, 1))),
      to: iso(new Date(Date.UTC(year, month, 0))),
    };
  if (preset === 'year') return { from: `${year}-01-01`, to: `${year}-12-31` };
  date.setUTCDate(date.getUTCDate() - (preset === '90' ? 89 : 29));
  return { from: iso(date), to: current };
}

export function isDatePreset(value: string): value is DatePreset {
  return ['month', 'previous', '30', '90', 'year'].includes(value);
}
