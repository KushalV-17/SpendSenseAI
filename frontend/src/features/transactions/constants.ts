import type { TransactionType } from '../../shared/types/ledger';
export const TRANSACTION_TYPES = [
  'EXPENSE',
  'INCOME',
  'TRANSFER',
  'REFUND',
  'REVERSAL',
  'UNKNOWN',
] as const satisfies readonly TransactionType[];
