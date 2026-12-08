/** Decimal text is preserved across the API boundary; never use Number for money. */
export type Decimal = string;
export type TransactionType = 'INCOME' | 'EXPENSE' | 'TRANSFER' | 'REFUND' | 'REVERSAL' | 'UNKNOWN';
export type CategorisationSource =
  'MANUAL' | 'USER_RULE' | 'MERCHANT_RULE' | 'KEYWORD_RULE' | 'AI' | 'UNRESOLVED';
export interface Category {
  id: string;
  name: string;
  type: 'INCOME' | 'EXPENSE' | 'BOTH';
}
export interface Transaction {
  id: string;
  transactionDate: string;
  amount: Decimal;
  currency: string;
  type: TransactionType;
  description: string;
  merchant: string | null;
  categoryId: string | null;
  categoryName: string | null;
  categorisationSource: CategorisationSource;
  categorisationConfidence: Decimal | number | null;
  needsReview: boolean;
  manualLocked: boolean;
  source: 'MANUAL' | 'CSV_IMPORT';
  accountLabel: string | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}
export interface TransactionPage {
  content: Transaction[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}
export interface TransactionFilters {
  currency: string;
  merchant: string;
  merchantExact: string;
  merchantMissing: string;
  search: string;
  from: string;
  to: string;
  type: string;
  categoryId: string;
  needsReview: string;
  sort: string;
  uncategorised: string;
}
export type DrillFilters = Partial<TransactionFilters>;
export interface TransactionValues {
  transactionDate: string;
  amount: Decimal;
  type: TransactionType;
  description: string;
  merchant: string;
  categoryId: string;
  accountLabel: string;
  notes: string;
}
export interface MerchantRule {
  id: string;
  merchant: string;
  matchMerchant: string;
  type: TransactionType;
  categoryId: string;
  categoryName: string;
}
export interface Suggestion {
  categoryId: string;
  categoryName: string;
  reason: string;
  confidence: Decimal;
}
export interface SuggestionResponse {
  status: string;
  message: string;
  suggestion: Suggestion | null;
}
export interface RequestState<T> {
  loading: boolean;
  data: T | null;
  error: string;
}
