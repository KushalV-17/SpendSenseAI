import type { Decimal, TransactionType } from '../../shared/types/ledger';
export interface CsvMapping {
  dateColumn: string;
  descriptionColumn: string;
  debitColumn: string;
  creditColumn: string;
  amountColumn: string;
  balanceColumn: string;
  referenceColumn: string;
  dateFormat: string;
  accountLabel: string;
}
export type CsvMappingResponse = Omit<
  CsvMapping,
  'debitColumn' | 'creditColumn' | 'amountColumn' | 'balanceColumn' | 'referenceColumn'
> & {
  debitColumn: string | null;
  creditColumn: string | null;
  amountColumn: string | null;
  balanceColumn: string | null;
  referenceColumn: string | null;
};
export interface ImportResult {
  importId: string;
  status: 'CONFIRMED';
  inserted: number;
  skipped: number;
  rejected: number;
  reviewRequired: number;
}
export type ImportStatus = 'UPLOADED' | 'PREVIEWED' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED';
export type RowStatus =
  'VALID' | 'INVALID' | 'EXACT_DUPLICATE' | 'DUPLICATE_CANDIDATE' | 'NEEDS_REVIEW';
export type DuplicateDecision = 'IMPORT' | 'SKIP';
export interface PreviewRow {
  rowNumber: number;
  date: string | null;
  description: string | null;
  amount: Decimal | null;
  balance: Decimal | null;
  reference: string | null;
  type: TransactionType | null;
  status: RowStatus;
  messages: string[];
}
export interface CsvPreview {
  importId: string;
  status: ImportStatus;
  expiresAt: string;
  previewVersion: number;
  mapping: CsvMappingResponse | null;
  headers: string[];
  sampleRows: string[][];
  summary: {
    totalRows: number;
    validRows: number;
    invalidRows: number;
    possibleDuplicates: number;
    needsReview: number;
  };
  rows: PreviewRow[];
}
export interface ImportBatch {
  importId: string;
  fileName: string;
  status: ImportStatus;
  totalRows: number;
  createdAt: string;
  confirmedAt: string | null;
  result: ImportResult | null;
}
export interface ImportHistoryPage {
  content: ImportBatch[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
