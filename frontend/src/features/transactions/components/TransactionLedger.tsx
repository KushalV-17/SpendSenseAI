import { useEffect, useState } from 'react';
import type { FormEvent, HTMLInputTypeAttribute } from 'react';
import type {
  Category,
  Transaction,
  TransactionFilters,
  TransactionPage,
  RequestState,
} from '../../../shared/types/ledger';
import { errorMessage, isAbortError } from '../../../shared/api/client';
import { money } from '../../../shared/lib/money';
import { dateLabel } from '../../../shared/lib/dates';
import { listTransactions } from '../api';
import { EMPTY_FILTERS } from '../lib/filters';
import { TRANSACTION_TYPES } from '../constants';
interface Props {
  active: boolean;
  filters: TransactionFilters;
  onFiltersChange: (filters: TransactionFilters) => void;
  revision: number;
  categories: Category[];
  categoriesLoading: boolean;
  categoriesError: string;
  onRetryCategories: () => void;
  notice: string;
  onAdd: () => void;
  onEdit: (transaction: Transaction) => void;
  onDelete: (transaction: Transaction) => void;
  onReview: (transaction: Transaction) => void;
  onRules: () => void;
  onHistory: () => void;
  onImport: () => void;
}
export default function TransactionLedger({
  active,
  filters,
  onFiltersChange,
  revision,
  categories,
  categoriesLoading,
  categoriesError,
  onRetryCategories,
  notice,
  onAdd,
  onEdit,
  onDelete,
  onReview,
  onRules,
  onHistory,
  onImport,
}: Props) {
  const [draft, setDraft] = useState(filters),
    [filterError, setFilterError] = useState('');
  const [page, setPage] = useState(0),
    [size, setSize] = useState(20),
    [retry, setRetry] = useState(0);
  const [listing, setListing] = useState<RequestState<TransactionPage>>({
    loading: true,
    data: null,
    error: '',
  });
  useEffect(() => {
    setDraft(filters);
    setPage(0);
    setFilterError('');
  }, [filters]);
  useEffect(() => {
    if (!active) return;
    const controller = new AbortController();
    let current = true;
    setListing({ loading: true, data: null, error: '' });
    listTransactions(filters, page, size, controller.signal)
      .then((data) => {
        if (!current) return;
        if (page > 0 && page >= data.totalPages) {
          setPage(Math.max(0, data.totalPages - 1));
          return;
        }
        setListing({ loading: false, data, error: '' });
      })
      .catch((error) => {
        if (current && !isAbortError(error))
          setListing({ loading: false, data: null, error: errorMessage(error) });
      });
    return () => {
      current = false;
      controller.abort();
    };
  }, [active, filters, page, size, revision, retry]);
  function applyFilters(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (draft.from && draft.to && draft.from > draft.to) {
      setFilterError('Start date must be on or before end date.');
      return;
    }
    setFilterError('');
    onFiltersChange({ ...draft });
    setPage(0);
  }
  function reviewFilter(unresolved: boolean) {
    const next = {
      ...filters,
      needsReview: unresolved ? '' : 'true',
      uncategorised: unresolved ? 'true' : '',
      categoryId: unresolved ? '' : filters.categoryId,
    };
    setDraft(next);
    onFiltersChange(next);
    setPage(0);
    setFilterError('');
  }
  function resetFilters() {
    setDraft(EMPTY_FILTERS);
    onFiltersChange(EMPTY_FILTERS);
    setFilterError('');
    setPage(0);
  }
  const data = listing.data;
  const field = (
    name: keyof TransactionFilters,
    label: string,
    type: HTMLInputTypeAttribute = 'text',
  ) => (
    <label>
      {label}
      <input
        type={type}
        value={draft[name]}
        onChange={(e) => setDraft({ ...draft, [name]: e.target.value })}
      />
    </label>
  );
  const select = (name: keyof TransactionFilters, label: string, options: [string, string][]) => (
    <label>
      {label}
      <select value={draft[name]} onChange={(e) => setDraft({ ...draft, [name]: e.target.value })}>
        {options.map(([value, text]) => (
          <option key={value} value={value}>
            {text}
          </option>
        ))}
      </select>
    </label>
  );

  return (
    <div hidden={!active}>
      <div className="page-heading">
        <div>
          <p className="eyebrow">A LITTLE CLARITY, EVERY DAY</p>
          <h1>Your transactions</h1>
          <p className="subtitle">Keep track of what comes in, goes out, and moves around.</p>
        </div>
        <div className="heading-actions">
          <button onClick={onRules}>Merchant rules</button>
          <button onClick={onHistory}>Import history</button>
          <button onClick={onImport}>Import statement</button>
          <button
            className="primary add"
            disabled={categoriesLoading || !!categoriesError}
            onClick={onAdd}
          >
            <span aria-hidden="true">＋</span> Add transaction
          </button>
        </div>
      </div>
      <div className="ledger-summary">
        <div>
          <span className="summary-icon">▤</span>
          <div>
            <span className="muted">Matching transactions</span>
            <strong>{data ? data.totalElements.toLocaleString('en-IN') : '—'}</strong>
          </div>
        </div>
        <p>
          {filters.currency
            ? `Amounts in ${filters.currency}`
            : 'Amounts carry their recorded currency'}{' '}
          · Dates shown as recorded
        </p>
        <span className="pill">MANUAL LEDGER</span>
      </div>
      <p role="status" className="notice">
        {notice}
      </p>
      {categoriesError && (
        <div className="error" role="alert">
          Categories could not be loaded: {categoriesError}{' '}
          <button onClick={onRetryCategories}>Retry categories</button>
        </div>
      )}
      <section className="ledger-card" aria-label="Transaction ledger">
        <form className="filters" onSubmit={applyFilters}>
          <div className="filter-heading">
            <h2>Transaction history</h2>
            <div className="review-tools">
              <button type="button" onClick={() => reviewFilter(false)}>
                Needs review only
              </button>
              <button type="button" onClick={() => reviewFilter(true)}>
                Uncategorised only
              </button>
            </div>
          </div>
          <div className="filter-grid">
            {field('search', 'Search description or merchant')}
            {field('currency', 'Currency')}
            {field('merchant', 'Merchant filter')}
            {select('merchantExact', 'Merchant matching', [
              ['', 'Contains'],
              ['true', 'Exact'],
            ])}
            {field('from', 'From', 'date')}
            {field('to', 'To', 'date')}
            {select('type', 'Type', [
              ['', 'All types'],
              ...TRANSACTION_TYPES.map<[string, string]>((t) => [t, t]),
            ])}
            {select('uncategorised', 'Category state', [
              ['', 'All category states'],
              ['true', 'Uncategorised'],
              ['false', 'Categorised'],
            ])}
            {select('categoryId', 'Category', [
              ['', 'All categories'],
              ...categories.map<[string, string]>((c) => [c.id, c.name]),
            ])}
            {select('needsReview', 'Review status', [
              ['', 'All transactions'],
              ['true', 'Needs review'],
              ['false', 'Reviewed'],
            ])}
            {select('sort', 'Sort by', [
              ['transactionDate,desc', 'Newest first'],
              ['transactionDate,asc', 'Oldest first'],
              ['amount,desc', 'Amount: high to low'],
              ['amount,asc', 'Amount: low to high'],
              ['createdAt,desc', 'Recently added'],
            ])}
            <div className="filter-buttons">
              <button type="submit">Apply filters</button>
              <button type="button" className="text-button" onClick={resetFilters}>
                Reset
              </button>
            </div>
          </div>
          {filterError && (
            <p role="alert" className="field-error">
              {filterError}
            </p>
          )}
        </form>
        {listing.loading && (
          <div className="state" role="status">
            <span className="spinner" />
            Loading your transactions…
          </div>
        )}
        {listing.error && (
          <div className="state error" role="alert">
            <h3>We couldn’t load your ledger</h3>
            <p>{listing.error}</p>
            <button onClick={() => setRetry((n) => n + 1)}>Try again</button>
          </div>
        )}
        {data && data.content.length === 0 && (
          <div className="state">
            <div className="empty-icon">▤</div>
            <h3>No transactions found</h3>
            <p>Add your first transaction or adjust the filters to see more.</p>
            <button onClick={resetFilters}>Clear filters</button>
          </div>
        )}
        {data && data.content.length > 0 && (
          <div className="table-scroll">
            <table>
              <caption className="sr-only">Transactions matching the applied filters</caption>
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Description</th>
                  <th>Category</th>
                  <th>Type</th>
                  <th className="amount">Amount</th>
                  <th>
                    <span className="sr-only">Actions</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((t) => (
                  <tr key={t.id}>
                    <td className="date">{dateLabel(t.transactionDate)}</td>
                    <td>
                      <strong className="description">{t.description}</strong>
                      <span className="merchant">
                        {t.merchant || t.accountLabel || 'Manual entry'}
                      </span>
                    </td>
                    <td>
                      {t.categoryName || <span className="muted">Uncategorised</span>}
                      {t.needsReview && <span className="review">Needs review</span>}
                      <span className="provenance">
                        {(t.categorisationSource || 'UNRESOLVED').replaceAll('_', ' ')}
                        {t.categorisationConfidence != null
                          ? ` · ${Math.round(Number(t.categorisationConfidence) * 100)}%`
                          : ''}
                        {t.manualLocked ? ' · Protected' : ''}
                      </span>
                    </td>
                    <td>
                      <span className={`type type-${t.type.toLowerCase()}`}>{t.type}</span>
                    </td>
                    <td className="amount money">{money(t.amount, t.currency)}</td>
                    <td>
                      <div className="row-actions">
                        <button
                          className="text-button"
                          disabled={categoriesLoading || !!categoriesError}
                          aria-label={`Review ${t.description}`}
                          onClick={() => onReview(t)}
                        >
                          Review
                        </button>
                        <button
                          className="text-button"
                          disabled={categoriesLoading || !!categoriesError}
                          aria-label={`Edit ${t.description}`}
                          onClick={() => onEdit(t)}
                        >
                          Edit
                        </button>
                        <button
                          className="text-button danger-text"
                          aria-label={`Delete ${t.description}`}
                          onClick={() => onDelete(t)}
                        >
                          Delete
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <footer className="pagination">
          <label>
            Rows per page{' '}
            <select
              value={size}
              onChange={(e) => {
                setSize(Number(e.target.value));
                setPage(0);
              }}
            >
              {[10, 20, 50, 100].map((n) => (
                <option key={n}>{n}</option>
              ))}
            </select>
          </label>
          <span>
            {data
              ? `${data.totalElements ? page * size + 1 : 0}–${Math.min((page + 1) * size, data.totalElements)} of ${data.totalElements}`
              : '—'}
          </span>
          <div>
            <button
              aria-label="Previous page"
              disabled={!data || page === 0}
              onClick={() => setPage((p) => p - 1)}
            >
              ←
            </button>
            <button
              aria-label="Next page"
              disabled={!data || data.last}
              onClick={() => setPage((p) => p + 1)}
            >
              →
            </button>
          </div>
        </footer>
      </section>
      <p className="footnote">
        A clearer ledger starts with one transaction. Transfers and refunds keep their own types.
      </p>
    </div>
  );
}
