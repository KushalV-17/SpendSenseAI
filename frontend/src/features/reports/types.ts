import type { Decimal, TransactionPage } from '../../shared/types/ledger';
export interface DateRange {
  from: string;
  to: string;
}
export type DatePreset = 'month' | 'previous' | '30' | '90' | 'year';
export interface Period extends DateRange {
  timeZone: string;
  startInclusive: string;
  endExclusive: string;
  calendarDays: number;
}
export interface Totals {
  income: Decimal;
  expenses: Decimal;
  refunds: Decimal;
  netExpensesAfterRefunds: Decimal;
  netSavings: Decimal;
  savingsRate: Decimal | null;
  netCashFlow: Decimal;
  transfers: Decimal;
  reversals: Decimal;
  unknownAmount: Decimal;
  transactionCount: number;
  incomeCount: number;
  expenseCount: number;
  refundCount: number;
  transferCount: number;
  reversalCount: number;
  unknownCount: number;
  needsReviewCount: number;
  uncategorisedCount: number;
}
export interface Coverage {
  firstTransactionDate: string | null;
  lastTransactionDate: string | null;
  observedTransactionDays: number;
  calendarDays: number;
  manualTransactions: number;
  csvTransactions: number;
  observedAccounts: string[];
  observedAccountCount: number;
  accountsTruncated: boolean;
  unlabelledAccountTransactions: number;
  observedImportBatches: number;
  otherCurrencies: Record<string, number>;
  complete: boolean;
  warnings: string[];
}
export interface Overview {
  currency: string;
  period: Period;
  totals: Totals;
  coverage: Coverage;
  definition: string;
  refundAdjustmentNotice: string;
}
export interface CategoryBucket {
  categoryId: string | null;
  categoryName: string;
  archived: boolean;
  amount: Decimal;
  count: number;
  percentage: Decimal | null;
}
export interface Breakdown {
  currency: string;
  period: Period;
  type: 'INCOME' | 'EXPENSE';
  totalAmount: Decimal;
  totalCount: number;
  categories: CategoryBucket[];
  sources: { source: string; amount: Decimal; count: number }[];
}
export interface Merchants {
  currency: string;
  period: Period;
  limit: number;
  totalExpenses: Decimal;
  totalExpenseCount: number;
  merchants: { merchantKey: string | null; merchantName: string; amount: Decimal; count: number }[];
  remainderAmount: Decimal;
  remainderCount: number;
}
export interface TopExpenses {
  currency: string;
  period: Period;
  limit: number;
  totalExpenses: Decimal;
  totalExpenseCount: number;
  transactions: {
    id: string;
    date: string;
    description: string;
    merchant: string | null;
    categoryId: string | null;
    categoryName: string | null;
    amount: Decimal;
    needsReview: boolean;
  }[];
  remainderAmount: Decimal;
  remainderCount: number;
}
export interface Trend {
  currency: string;
  period: Period;
  totals: Totals;
  months: { month: string; period: Period; totals: Totals }[];
}
export interface Review {
  currency: string;
  period: Period;
  pendingCount: number;
  pendingAmount: Decimal;
  needsReviewCount: number;
  needsReviewAmount: Decimal;
  uncategorisedCount: number;
  uncategorisedAmount: Decimal;
  unknownCount: number;
  types: { type: string; amount: Decimal; count: number; includedInCoreTotals: boolean }[];
  definition: string;
}
export type ComparisonMetric =
  'income' | 'expenses' | 'refunds' | 'netExpensesAfterRefunds' | 'netSavings';
export interface Comparison {
  currency: string;
  comparisonMode: 'PREVIOUS_CALENDAR_MONTHS' | 'PREVIOUS_EQUAL_LENGTH_PERIOD';
  current: Overview;
  previous: Overview;
  changes: Record<
    ComparisonMetric,
    {
      current: Decimal;
      previous: Decimal;
      absoluteChange: Decimal;
      percentageChange: Decimal | null;
    }
  >;
  savingsRate: {
    current: Decimal | null;
    previous: Decimal | null;
    percentagePointChange: Decimal | null;
  };
  percentageChangeDefinition: string;
}
export interface DashboardData {
  overview: Overview;
  expenses: Breakdown;
  income: Breakdown;
  trend: Trend;
  merchants: Merchants;
  top: TopExpenses;
  review: Review;
  comparison: Comparison;
  recent: TransactionPage;
}
