import type { Transaction } from '../../shared/types/ledger';
export function transaction(overrides: Partial<Transaction> = {}): Transaction {
  return {
    id: 'tx',
    transactionDate: '2026-11-01',
    amount: '50.00',
    currency: 'INR',
    type: 'EXPENSE',
    description: 'Synthetic transaction',
    merchant: null,
    categoryId: null,
    categoryName: null,
    categorisationSource: 'UNRESOLVED',
    categorisationConfidence: null,
    needsReview: true,
    manualLocked: false,
    source: 'MANUAL',
    accountLabel: null,
    notes: null,
    createdAt: '2026-11-01T00:00:00Z',
    updatedAt: '2026-11-01T00:00:00Z',
    ...overrides,
  };
}
