import type { Decimal } from '../../shared/types/ledger';
export interface DataStatus {
  resetEnabled: boolean;
  transactions: number;
  imports: number;
  rules: number;
  customCategories: number;
}
export interface ExportRow {
  id: string;
  transactionDate: string;
  amount: Decimal;
  currency: string;
  type: string;
  description: string;
  merchant: string | null;
  categoryId: string | null;
  categoryName: string | null;
  categorisationSource: string;
  confidence: Decimal | null;
  needsReview: boolean;
  source: string;
  accountLabel: string | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}
export interface LedgerExport {
  version: number;
  exportedAt: string;
  scope: string;
  from: string | null;
  to: string | null;
  transactions: ExportRow[];
}
