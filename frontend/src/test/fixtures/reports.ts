import type {
  Period,
  Totals,
  Overview,
  Breakdown,
  Trend,
  Merchants,
  TopExpenses,
  Review,
  Comparison,
} from '../../features/reports/types';
import type { TransactionPage } from '../../shared/types/ledger';
import { transaction } from './ledger';
export const period: Period = {
  from: '2026-11-01',
  to: '2026-11-30',
  timeZone: 'Asia/Kolkata',
  calendarDays: 30,
  startInclusive: '2026-11-01T00:00:00+05:30',
  endExclusive: '2026-12-01T00:00:00+05:30',
};
export const totals: Totals = {
  income: '1500.30',
  expenses: '350.40',
  refunds: '20.00',
  netExpensesAfterRefunds: '330.40',
  netSavings: '1149.90',
  savingsRate: '76.64',
  netCashFlow: '1149.90',
  transfers: '999.99',
  reversals: '15.00',
  unknownAmount: '77.77',
  transactionCount: 9,
  incomeCount: 2,
  expenseCount: 3,
  refundCount: 1,
  transferCount: 1,
  reversalCount: 1,
  unknownCount: 1,
  needsReviewCount: 2,
  uncategorisedCount: 5,
};
interface ReportMap {
  overview: Overview;
  'expense-breakdown': Breakdown;
  'income-breakdown': Breakdown;
  'monthly-trend': Trend;
  'top-merchants': Merchants;
  'top-expenses': TopExpenses;
  uncategorised: Review;
  'period-comparison': Comparison;
}
function fixtures(): ReportMap {
  const overview: Overview = {
    currency: 'INR',
    period,
    totals,
    coverage: {
      firstTransactionDate: '2026-11-01',
      lastTransactionDate: '2026-11-30',
      observedTransactionDays: 7,
      calendarDays: 30,
      manualTransactions: 9,
      csvTransactions: 0,
      observedAccounts: ['Savings', 'Wallet'],
      observedAccountCount: 2,
      accountsTruncated: false,
      unlabelledAccountTransactions: 2,
      observedImportBatches: 0,
      otherCurrencies: { USD: 1 },
      complete: false,
      warnings: ['Observed records do not prove complete account coverage.'],
    },
    definition: 'Income minus gross expenses. Refunds and transfers excluded.',
    refundAdjustmentNotice: 'Refunds are unlinked and separately reported.',
  };
  const expenses: Breakdown = {
    currency: 'INR',
    period,
    type: 'EXPENSE',
    totalAmount: '350.40',
    totalCount: 3,
    categories: [
      {
        categoryId: 'grocery',
        categoryName: 'Groceries',
        archived: false,
        amount: '300.15',
        count: 2,
        percentage: '85.66',
      },
      {
        categoryId: null,
        categoryName: 'Uncategorised',
        archived: false,
        amount: '50.25',
        count: 1,
        percentage: '14.34',
      },
    ],
    sources: [{ source: 'MANUAL', amount: '350.40', count: 3 }],
  };
  const income: Breakdown = {
    currency: 'INR',
    period,
    type: 'INCOME',
    totalAmount: '1500.30',
    totalCount: 2,
    categories: [
      {
        categoryId: 'salary',
        categoryName: 'Salary',
        archived: false,
        amount: '1500.30',
        count: 2,
        percentage: '100.00',
      },
    ],
    sources: [{ source: 'MANUAL', amount: '1500.30', count: 2 }],
  };
  const previous: Overview = {
    ...overview,
    period: {
      ...period,
      from: '2026-10-01',
      to: '2026-10-31',
      calendarDays: 31,
      startInclusive: '2026-10-01T00:00:00+05:30',
      endExclusive: '2026-11-01T00:00:00+05:30',
    },
    totals: {
      ...totals,
      income: '2000.00',
      expenses: '1000.00',
      netSavings: '1000.00',
      netCashFlow: '1000.00',
      savingsRate: '50.00',
    },
  };
  const changes: Comparison['changes'] = {
    income: {
      current: '1500.30',
      previous: '2000.00',
      absoluteChange: '-499.70',
      percentageChange: '-24.99',
    },
    expenses: {
      current: '350.40',
      previous: '1000.00',
      absoluteChange: '-649.60',
      percentageChange: '-64.96',
    },
    refunds: {
      current: '20.00',
      previous: '0.00',
      absoluteChange: '20.00',
      percentageChange: null,
    },
    netExpensesAfterRefunds: {
      current: '330.40',
      previous: '1000.00',
      absoluteChange: '-669.60',
      percentageChange: '-66.96',
    },
    netSavings: {
      current: '1149.90',
      previous: '1000.00',
      absoluteChange: '149.90',
      percentageChange: '14.99',
    },
  };
  return {
    overview,
    'expense-breakdown': expenses,
    'income-breakdown': income,
    'monthly-trend': {
      currency: 'INR',
      period,
      totals,
      months: [{ month: '2026-11', period, totals }],
    },
    'top-merchants': {
      currency: 'INR',
      period,
      limit: 10,
      totalExpenses: '350.40',
      totalExpenseCount: 3,
      merchants: [
        { merchantKey: 'market', merchantName: 'Market', amount: '300.15', count: 2 },
        { merchantKey: null, merchantName: 'Unknown merchant', amount: '50.25', count: 1 },
      ],
      remainderAmount: '0.00',
      remainderCount: 0,
    },
    'top-expenses': {
      currency: 'INR',
      period,
      limit: 1,
      totalExpenses: '350.40',
      totalExpenseCount: 3,
      transactions: [
        {
          id: 'exp',
          date: '2026-11-15',
          description: 'Synthetic shop',
          merchant: 'Market',
          categoryId: 'grocery',
          categoryName: 'Groceries',
          amount: '200.10',
          needsReview: true,
        },
      ],
      remainderAmount: '150.30',
      remainderCount: 2,
    },
    uncategorised: {
      currency: 'INR',
      period,
      pendingCount: 6,
      pendingAmount: '1843.31',
      needsReviewCount: 2,
      needsReviewAmount: '700.30',
      uncategorisedCount: 5,
      uncategorisedAmount: '1643.21',
      unknownCount: 1,
      types: [],
      definition: 'Pending groups overlap.',
    },
    'period-comparison': {
      currency: 'INR',
      comparisonMode: 'PREVIOUS_CALENDAR_MONTHS',
      current: overview,
      previous,
      changes,
      savingsRate: { current: '76.64', previous: '50.00', percentagePointChange: '26.64' },
      percentageChangeDefinition: 'Uses absolute previous value.',
    },
  };
}
export function reportFixture<K extends keyof ReportMap>(route: K): ReportMap[K];
export function reportFixture(route: string | undefined): unknown;
export function reportFixture(route: string | undefined): unknown {
  const items = fixtures();
  if (!route || !Object.hasOwn(items, route))
    throw new Error(`Unknown synthetic report route: ${route}`);
  return structuredClone(items[route as keyof ReportMap]);
}
export const recent: TransactionPage = {
  content: [
    transaction({
      id: 'recent',
      transactionDate: '2026-11-30',
      description: 'Synthetic salary',
      type: 'INCOME',
      amount: '500.20',
      currency: 'INR',
    }),
  ],
  page: 0,
  size: 5,
  totalElements: 1,
  totalPages: 1,
  first: true,
  last: true,
};
