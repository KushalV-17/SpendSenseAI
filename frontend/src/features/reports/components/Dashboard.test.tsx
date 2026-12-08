import type { Mock } from 'vitest';
import { it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Dashboard from './Dashboard';
import App from '../../../app/App';
import { request as apiRequest } from '../../../shared/api/client';
import { reportFixture, recent } from '../../../test/fixtures/reports';
const request: Mock<(path: string, options?: RequestInit) => Promise<unknown>> =
  vi.mocked(apiRequest);
vi.mock(import('../../../shared/api/client'), async (original) => ({
  ...(await original()),
  request: vi.fn(),
}));
beforeEach(() => {
  location.hash = '';
  request.mockReset();
  request.mockImplementation((path) =>
    Promise.resolve(
      path === '/categories'
        ? []
        : path.startsWith('/transactions')
          ? recent
          : reportFixture(path.split('?')[0].split('/').pop()),
    ),
  );
});
it('renders fixture totals and reconciled chart totals, and drills down exactly', async () => {
  const drill = vi.fn();
  render(<Dashboard revision={0} onAdd={() => {}} onImport={() => {}} onDrill={drill} />);
  await screen.findByText('₹1,149.90');
  expect(screen.getByText('76.64%')).toBeInTheDocument();
  expect(screen.getByText(/Category total: ₹350.40/)).toBeInTheDocument();
  expect(screen.getByText(/Period income ₹1,500.30 · expenses ₹350.40/)).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: /Groceries\s*₹300.15/ }));
  expect(drill).toHaveBeenLastCalledWith(
    expect.objectContaining({ type: 'EXPENSE', categoryId: 'grocery', currency: 'INR' }),
  );
  await userEvent.click(screen.getByRole('button', { name: /Unknown merchant\s*₹50.25/ }));
  expect(drill).toHaveBeenLastCalledWith(expect.objectContaining({ merchantMissing: 'true' }));
  await userEvent.click(screen.getByRole('button', { name: /Market\s*₹300.15/ }));
  expect(drill).toHaveBeenLastCalledWith(
    expect.objectContaining({ merchant: 'market', merchantExact: 'true' }),
  );
});
it('supports custom dates, errors, retry and negative savings without income', async () => {
  request.mockImplementation((path) => {
    const result = path.startsWith('/transactions')
      ? recent
      : reportFixture(path.split('?')[0].split('/').pop());
    if (path.includes('/overview')) {
      const overview = reportFixture('overview');
      overview.totals = {
        ...overview.totals,
        income: '0.00',
        netSavings: '-350.40',
        savingsRate: null,
      };
      return Promise.resolve(overview);
    }
    return Promise.resolve(result);
  });
  render(<Dashboard revision={0} onAdd={() => {}} onImport={() => {}} onDrill={() => {}} />);
  expect(await screen.findByText('-₹350.40')).toBeInTheDocument();
  expect(screen.getByText('Not available')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Report from'), { target: { value: '2026-11-01' } });
  fireEvent.change(screen.getByLabelText('Report to'), { target: { value: '2026-11-30' } });
  await userEvent.click(screen.getByRole('button', { name: 'Update report' }));
  await waitFor(() =>
    expect(request.mock.calls.some(([p]) => p.includes('from=2026-11-01&to=2026-11-30'))).toBe(
      true,
    ),
  );
});
it('shows retryable failures without fabricated totals', async () => {
  request.mockRejectedValue(new Error('Reports offline'));
  render(<Dashboard revision={0} onAdd={() => {}} onImport={() => {}} onDrill={() => {}} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Reports offline');
  expect(screen.queryByText('₹1,149.90')).not.toBeInTheDocument();
  request.mockImplementation((path) =>
    Promise.resolve(
      path.startsWith('/transactions')
        ? recent
        : reportFixture(path.split('?')[0].split('/').pop()),
    ),
  );
  await userEvent.click(screen.getByRole('button', { name: 'Retry report' }));
  expect(await screen.findByText('₹1,149.90')).toBeInTheDocument();
});
it('applies dashboard drill-down filters to the actual ledger request', async () => {
  render(<App />);
  await userEvent.click(screen.getByRole('link', { name: /Dashboard/ }));
  await screen.findByText('₹1,149.90');
  await userEvent.click(screen.getByRole('button', { name: /Groceries\s*₹300.15/ }));
  await waitFor(() =>
    expect(
      request.mock.calls.some(
        ([p]) =>
          p.startsWith('/transactions?') &&
          p.includes('categoryId=grocery') &&
          p.includes('type=EXPENSE') &&
          p.includes('currency=INR'),
      ),
    ).toBe(true),
  );
  expect(screen.getByLabelText('Category', { exact: true })).toBeVisible();
});

it('keeps the same visual scale across months with different totals', async () => {
  request.mockImplementation((path) => {
    const result = path.startsWith('/transactions')
      ? recent
      : reportFixture(path.split('?')[0].split('/').pop());
    if (path.includes('/monthly-trend')) {
      const trend = reportFixture('monthly-trend');
      trend.months.push({
        ...trend.months[0],
        month: '2026-12',
        totals: { ...trend.months[0].totals, income: '150.03', expenses: '0.00' },
      });
      return Promise.resolve(trend);
    }
    return Promise.resolve(result);
  });
  render(<Dashboard revision={0} onAdd={() => {}} onImport={() => {}} onDrill={() => {}} />);
  await screen.findByText('₹1,149.90');
  const table = screen.getByRole('table', {
      name: 'Monthly exact income and gross expenses, with relative bars',
    }),
    rows = within(table).getAllByRole('row');
  expect(rows[1].querySelector('.income > span')).toHaveStyle({ width: '100%' });
  expect(rows[2].querySelector('.income > span')).toHaveStyle({ width: '10%' });
});
