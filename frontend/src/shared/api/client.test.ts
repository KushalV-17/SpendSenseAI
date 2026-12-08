import { it, expect, vi, afterEach } from 'vitest';
import { request } from './client';
import { transactionBody, validAmount } from '../../features/transactions/lib/form';
import { money } from '../lib/money';
afterEach(() => vi.unstubAllGlobals());
it('preserves cents for the maximum supported amount in requests and responses', async () => {
  const amount = '9999999999999999.99';
  expect(transactionBody({ amount })).toContain('"amount":' + amount);
  vi.stubGlobal(
    'fetch',
    vi
      .fn()
      .mockResolvedValue({ ok: true, status: 200, text: async () => '{"amount":' + amount + '}' }),
  );
  expect((await request<{ amount: string }>('/transactions')).amount).toBe(amount);
  expect(money(amount)).toBe('₹9,99,99,99,99,99,99,999.99');
});
it('validates positive decimal money and rejects exponent, signs, and extra decimals', () => {
  for (const value of ['0', '-1', '1e3', '1.001', 'abc', '10000000000000000'])
    expect(validAmount(value)).toBe(false);
  expect(validAmount('0.01')).toBe(true);
  expect(transactionBody({ amount: '001.50' })).toContain('"amount":1.50');
});
it('supports no-content responses and exposes validation errors', async () => {
  vi.stubGlobal(
    'fetch',
    vi
      .fn()
      .mockResolvedValueOnce({ status: 204 })
      .mockResolvedValueOnce({
        ok: false,
        status: 400,
        text: async () =>
          JSON.stringify({ message: 'Validation failed', fieldErrors: { amount: 'Invalid' } }),
      }),
  );
  expect(await request('/transactions/id', { method: 'DELETE' })).toBeNull();
  await expect(request<{ amount: string }>('/transactions')).rejects.toMatchObject({
    fields: { amount: 'Invalid' },
  });
});
it('preserves signed balance precision including negative amounts below one rupee', async () => {
  vi.stubGlobal(
    'fetch',
    vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      text: async () => '{"balance":-0.50,"amount":10.25}',
    }),
  );
  const data = await request<{ balance: string; amount: string }>('/imports/id/preview');
  expect(data.balance).toBe('-0.50');
  expect(money(data.balance)).toBe('-₹0.50');
});
