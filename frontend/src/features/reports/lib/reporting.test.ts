import { it, expect } from 'vitest';
import { minor, sumMoney, barWidth, dateRange } from './reporting';
it('reconciles large decimal totals without precision loss', () => {
  expect(sumMoney(['9999999999999999.99', '9999999999999999.96'])).toBe('19999999999999999.95');
  expect(sumMoney(['0.10', '0.20', '-0.50'])).toBe('-0.20');
  expect(minor('-123.45')).toBe(-12345n);
  expect(() => minor('1e5')).toThrow();
  expect(barWidth('0.20', '0.30')).toBe(66.66);
  expect(barWidth('0.00', '0.00')).toBe(0);
});
it('uses inclusive calendar presets across year and leap boundaries', () => {
  expect(dateRange('previous', '2026-01-15')).toEqual({ from: '2025-12-01', to: '2025-12-31' });
  expect(dateRange('month', '2024-02-29')).toEqual({ from: '2024-02-01', to: '2024-02-29' });
  expect(dateRange('30', '2026-01-01')).toEqual({ from: '2025-12-03', to: '2026-01-01' });
  expect(dateRange('year', '2026-12-08')).toEqual({ from: '2026-01-01', to: '2026-12-31' });
});
