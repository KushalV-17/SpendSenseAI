import type { TransactionFilters } from '../../../shared/types/ledger';
export const EMPTY_FILTERS: TransactionFilters = {
  currency: '',
  merchant: '',
  merchantExact: '',
  merchantMissing: '',
  search: '',
  from: '',
  to: '',
  type: '',
  categoryId: '',
  needsReview: '',
  sort: 'transactionDate,desc',
  uncategorised: '',
};
