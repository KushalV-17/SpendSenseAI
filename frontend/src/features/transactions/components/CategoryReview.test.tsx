import type { Mock } from 'vitest';
import { transaction } from '../../../test/fixtures/ledger';
import type { Category } from '../../../shared/types/ledger';
import { it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import CategoryReview from './CategoryReview';
import MerchantRules from './MerchantRules';
import { request as apiRequest, ApiError } from '../../../shared/api/client';
const request: Mock<(path: string, options?: RequestInit) => Promise<unknown>> =
  vi.mocked(apiRequest);
vi.mock(import('../../../shared/api/client'), async (original) => ({
  ...(await original()),
  request: vi.fn(),
}));
beforeEach(() => {
  request.mockReset();
});
const row = transaction({
  id: 't1',
  type: 'EXPENSE',
  description: 'UPI/DR/FAKE12345/ODD SHOP/fake@bank',
  merchant: 'ODD SHOP',
  categoryId: null,
  categorisationSource: 'UNRESOLVED',
  needsReview: true,
});
const categories: Category[] = [{ id: 'c1', name: 'Groceries', type: 'EXPENSE' }];
it('saves a corrected merchant/category with an optional reusable rule', async () => {
  request.mockResolvedValue({});
  const updated = vi.fn();
  render(
    <CategoryReview
      transaction={row}
      categories={categories}
      onClose={() => {}}
      onUpdated={updated}
    />,
  );
  expect(screen.getByRole('checkbox', { name: /Save a reusable/ })).toBeDisabled();
  await userEvent.clear(screen.getByLabelText('Merchant'));
  await userEvent.type(screen.getByLabelText('Merchant'), 'Friendly Grocer');
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Correct category' }), 'c1');
  await userEvent.click(screen.getByRole('checkbox', { name: /Save a reusable/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Save correction' }));
  expect(JSON.parse(String(request.mock.calls[0][1]?.body))).toEqual({
    categoryId: 'c1',
    merchant: 'Friendly Grocer',
    saveRule: true,
  });
  expect(updated).toHaveBeenCalled();
});
it('requires explicit permission to replace a manually confirmed category', async () => {
  request.mockResolvedValue({});
  render(
    <CategoryReview
      transaction={{ ...row, categoryId: 'c1', manualLocked: true, categorisationSource: 'MANUAL' }}
      categories={categories}
      onClose={() => {}}
      onUpdated={() => {}}
    />,
  );
  await userEvent.click(screen.getByRole('button', { name: 'Re-run automatic rules' }));
  expect(JSON.parse(String(request.mock.calls[0][1]?.body))).toEqual({ overrideManual: false });
  await userEvent.click(screen.getByRole('checkbox', { name: /Allow replacing/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Re-run automatic rules' }));
  expect(JSON.parse(String(request.mock.calls[1][1]?.body))).toEqual({ overrideManual: true });
});
it('retains correction inputs after a failed save', async () => {
  request.mockRejectedValue(new ApiError('Category is archived'));
  render(
    <CategoryReview
      transaction={row}
      categories={categories}
      onClose={() => {}}
      onUpdated={() => {}}
    />,
  );
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Correct category' }), 'c1');
  await userEvent.click(screen.getByRole('button', { name: 'Save correction' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Category is archived');
  expect(screen.getByRole('combobox', { name: 'Correct category' })).toHaveValue('c1');
});
it('requires confirmation before removing a reusable rule', async () => {
  request
    .mockResolvedValueOnce([
      {
        id: 'r1',
        merchant: 'Friendly Grocer',
        matchMerchant: 'odd shop',
        type: 'EXPENSE',
        categoryName: 'Groceries',
      },
    ])
    .mockResolvedValueOnce(null);
  render(<MerchantRules onClose={() => {}} />);
  await screen.findByText('Friendly Grocer');
  await userEvent.click(screen.getByRole('button', { name: 'Remove rule for Friendly Grocer' }));
  expect(request.mock.calls.some(([, opts]) => opts?.method === 'DELETE')).toBe(false);
  await userEvent.click(screen.getByRole('button', { name: 'Confirm removal' }));
  expect(await screen.findByText('No reusable merchant rules yet.')).toBeInTheDocument();
});
it('previews an optional suggestion and only saves after explicit correction', async () => {
  request
    .mockResolvedValueOnce({
      status: 'SUGGESTED',
      message: 'Not saved',
      suggestion: {
        categoryId: 'c1',
        categoryName: 'Groceries',
        reason: 'Synthetic example',
        confidence: '0.750',
      },
    })
    .mockResolvedValueOnce({});
  render(
    <CategoryReview
      transaction={row}
      categories={categories}
      onClose={() => {}}
      onUpdated={() => {}}
    />,
  );
  await userEvent.click(screen.getByRole('button', { name: 'Request optional suggestion' }));
  await screen.findByText('Not saved');
  expect(request.mock.calls).toHaveLength(1);
  await userEvent.click(screen.getByRole('button', { name: 'Use suggestion in form' }));
  expect(screen.getByRole('combobox', { name: 'Correct category' })).toHaveValue('c1');
  expect(request.mock.calls).toHaveLength(1);
  await userEvent.click(screen.getByRole('button', { name: 'Save correction' }));
  expect(JSON.parse(String(request.mock.calls[1][1]?.body)).categoryId).toBe('c1');
});
it('rejects suggestions without writing to the ledger', async () => {
  request.mockResolvedValue({
    status: 'SUGGESTED',
    message: 'Not saved',
    suggestion: {
      categoryId: 'c1',
      categoryName: 'Groceries',
      reason: 'Synthetic example',
      confidence: '0.750',
    },
  });
  render(
    <CategoryReview
      transaction={row}
      categories={categories}
      onClose={() => {}}
      onUpdated={() => {}}
    />,
  );
  await userEvent.click(screen.getByRole('button', { name: 'Request optional suggestion' }));
  await userEvent.click(await screen.findByRole('button', { name: 'Reject suggestion' }));
  expect(screen.getByRole('combobox', { name: 'Correct category' })).toHaveValue('');
  expect(request.mock.calls).toHaveLength(1);
});
