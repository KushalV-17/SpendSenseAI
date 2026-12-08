import { transaction } from '../test/fixtures/ledger';
import type { Mock } from 'vitest';
import { it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import App from './App';
import TransactionForm from '../features/transactions/components/TransactionForm';
import { request as apiRequest, ApiError } from '../shared/api/client';
const request: Mock<(path: string, options?: RequestInit) => Promise<unknown>> =
  vi.mocked(apiRequest);
vi.mock(import('../shared/api/client'), async (original) => ({
  ...(await original()),
  request: vi.fn(),
}));
const row = transaction({
  id: 'tx1',
  transactionDate: '2026-11-01',
  amount: '123.45',
  currency: 'INR',
  type: 'EXPENSE',
  description: 'Groceries',
  merchant: 'Shop',
  needsReview: true,
  categoryId: null,
});
const page = (rows = [row], extra = {}) => ({
  content: rows,
  page: 0,
  size: 20,
  totalElements: rows.length,
  totalPages: 1,
  first: true,
  last: true,
  ...extra,
});
beforeEach(() => {
  request.mockReset();
});
function respond(data = page()) {
  request.mockImplementation((path) => Promise.resolve(path === '/categories' ? [] : data));
}

it('shows loading followed by empty state', async () => {
  let complete: ((value: unknown) => void) | undefined;
  request.mockImplementation((path) =>
    path === '/categories'
      ? Promise.resolve([])
      : new Promise((r) => {
          complete = r;
        }),
  );
  render(<App />);
  expect(screen.getByText('Loading your transactions…')).toBeInTheDocument();
  if (!complete) throw new Error('Ledger request was not started');
  complete(page([]));
  expect(await screen.findByText('No transactions found')).toBeInTheDocument();
});
it('retries a failed ledger request', async () => {
  request.mockImplementation((path) =>
    path === '/categories' ? Promise.resolve([]) : Promise.reject(new ApiError('Offline')),
  );
  render(<App />);
  expect(await screen.findByText('Offline')).toBeInTheDocument();
  respond();
  await userEvent.click(screen.getByRole('button', { name: 'Try again' }));
  expect(await screen.findByText('Groceries')).toBeInTheDocument();
});
it('applies filters and changes page', async () => {
  respond(page([row], { last: false, totalElements: 40, totalPages: 2 }));
  render(<App />);
  await screen.findByText('Groceries');
  await userEvent.type(screen.getByLabelText('Search description or merchant'), 'cafe');
  await userEvent.click(screen.getByRole('button', { name: 'Apply filters' }));
  await waitFor(() =>
    expect(
      request.mock.calls.some(([path]) => path.includes('search=cafe') && path.includes('page=0')),
    ).toBe(true),
  );
  await screen.findByText('Groceries');
  await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
  await waitFor(() =>
    expect(request.mock.calls.some(([path]) => path.includes('page=1'))).toBe(true),
  );
});
it('requires a positive amount and description without calling save', async () => {
  const save = vi.fn();
  render(<TransactionForm categories={[]} onSave={save} onClose={() => {}} />);
  await userEvent.type(screen.getByLabelText('Amount (INR)'), '0');
  await userEvent.click(screen.getByRole('button', { name: 'Save transaction' }));
  expect(screen.getByText('Enter a description.')).toBeInTheDocument();
  expect(screen.getByText(/Enter a positive amount/)).toBeInTheDocument();
  expect(save).not.toHaveBeenCalled();
});
it('adds a transaction and refreshes the ledger', async () => {
  respond();
  render(<App />);
  await screen.findByText('Groceries');
  await userEvent.click(screen.getByRole('button', { name: 'Add transaction' }));
  await userEvent.type(screen.getByLabelText('Amount (INR)'), '50.25');
  await userEvent.type(screen.getByLabelText('Description'), 'Coffee');
  await userEvent.click(screen.getByRole('button', { name: 'Save transaction' }));
  await screen.findByText('Transaction added.');
  const call = request.mock.calls.find(([, opts]) => opts?.method === 'POST');
  expect(JSON.parse(String(call?.[1]?.body))).toMatchObject({
    amount: 50.25,
    description: 'Coffee',
    type: 'EXPENSE',
    categoryId: null,
  });
});
it('retains form values and shows a failed save', async () => {
  const save = vi.fn().mockRejectedValue(new ApiError('Save failed'));
  render(<TransactionForm categories={[]} transaction={row} onSave={save} onClose={() => {}} />);
  await userEvent.click(screen.getByRole('button', { name: 'Save transaction' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Save failed');
  expect(screen.getByLabelText('Description')).toHaveValue('Groceries');
});
it('edits a transaction through PUT', async () => {
  respond();
  render(<App />);
  await screen.findByText('Groceries');
  await userEvent.click(screen.getByRole('button', { name: 'Edit Groceries' }));
  await userEvent.clear(screen.getByLabelText('Description'));
  await userEvent.type(screen.getByLabelText('Description'), 'Weekly food');
  await userEvent.click(screen.getByRole('button', { name: 'Save transaction' }));
  await screen.findByText('Transaction updated.');
  expect(
    request.mock.calls.find(
      ([path, opts]) => path === '/transactions/tx1' && opts?.method === 'PUT',
    ),
  ).toBeTruthy();
});
it('requires delete confirmation, supports cancellation, and sends DELETE', async () => {
  respond();
  render(<App />);
  await screen.findByText('Groceries');
  await userEvent.click(screen.getByRole('button', { name: 'Delete Groceries' }));
  expect(request.mock.calls.some(([, opts]) => opts?.method === 'DELETE')).toBe(false);
  await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Delete Groceries' }));
  await userEvent.click(
    within(screen.getByRole('dialog')).getByRole('button', { name: 'Delete transaction' }),
  );
  await screen.findByText('Transaction deleted.');
  expect(
    request.mock.calls.some(
      ([path, opts]) => path === '/transactions/tx1' && opts?.method === 'DELETE',
    ),
  ).toBe(true);
});
