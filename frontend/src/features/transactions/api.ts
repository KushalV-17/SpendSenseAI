import { request } from '../../shared/api/client';
import type {
  Category,
  Transaction,
  TransactionPage,
  TransactionFilters,
  TransactionValues,
} from '../../shared/types/ledger';
import { transactionBody } from './lib/form';

export function listCategories(signal: AbortSignal): Promise<Category[]> {
  return request<Category[]>('/categories', { signal });
}
export function listTransactions(
  filters: TransactionFilters,
  page: number,
  size: number,
  signal: AbortSignal,
): Promise<TransactionPage> {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  for (const [key, value] of Object.entries(filters)) if (value) query.set(key, value);
  return request<TransactionPage>(`/transactions?${query}`, { signal });
}
export function saveTransaction(values: TransactionValues, id?: string): Promise<Transaction> {
  return request<Transaction>(`/transactions${id ? '/' + id : ''}`, {
    method: id ? 'PUT' : 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: transactionBody(values),
  });
}
export function deleteTransaction(id: string): Promise<void> {
  return request<void>(`/transactions/${id}`, { method: 'DELETE' });
}
