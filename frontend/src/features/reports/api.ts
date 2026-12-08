import { request } from '../../shared/api/client';
import type { TransactionPage } from '../../shared/types/ledger';
import type {
  DateRange,
  DashboardData,
  Overview,
  Breakdown,
  Trend,
  Merchants,
  TopExpenses,
  Review,
  Comparison,
} from './types';

export async function fetchDashboard(
  range: DateRange,
  currency: string,
  signal: AbortSignal,
): Promise<DashboardData> {
  const query = new URLSearchParams({ ...range, currency });
  const [overview, expenses, income, trend, merchants, top, review, comparison, recent] =
    await Promise.all([
      request<Overview>(`/reports/overview?${query}`, { signal }),
      request<Breakdown>(`/reports/expense-breakdown?${query}`, { signal }),
      request<Breakdown>(`/reports/income-breakdown?${query}`, { signal }),
      request<Trend>(`/reports/monthly-trend?${query}`, { signal }),
      request<Merchants>(`/reports/top-merchants?${query}`, { signal }),
      request<TopExpenses>(`/reports/top-expenses?${query}`, { signal }),
      request<Review>(`/reports/uncategorised?${query}`, { signal }),
      request<Comparison>(`/reports/period-comparison?${query}`, { signal }),
      request<TransactionPage>(`/transactions?${query}&size=5&sort=transactionDate,desc`, {
        signal,
      }),
    ]);
  return { overview, expenses, income, trend, merchants, top, review, comparison, recent };
}
