import type { FormEvent } from 'react';
import type { DrillFilters, RequestState } from '../../../shared/types/ledger';
import type { DashboardData } from '../types';
import { fetchDashboard } from '../api';
export interface DashboardProps {
  revision: number;
  onDrill: (filters: DrillFilters) => void;
  onAdd: () => void;
  onImport: () => void;
}
import { useEffect, useState } from 'react';
import { errorMessage, isAbortError } from '../../../shared/api/client';
import { money } from '../../../shared/lib/money';
import { dateLabel } from '../../../shared/lib/dates';
import { minor, barWidth, dateRange, sumMoney, isDatePreset } from '../lib/reporting';

export default function Dashboard({ revision, onDrill, onAdd, onImport }: DashboardProps) {
  const [preset, setPreset] = useState('month'),
    [draft, setDraft] = useState(() => dateRange('month'));
  const [range, setRange] = useState(draft),
    [currency, setCurrency] = useState('INR'),
    [selectedCurrency, setSelectedCurrency] = useState('INR');
  const [state, setState] = useState<RequestState<DashboardData>>({
      loading: true,
      data: null,
      error: '',
    }),
    [retry, setRetry] = useState(0),
    [error, setError] = useState('');
  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setState({ loading: true, data: null, error: '' });
    fetchDashboard(range, selectedCurrency, controller.signal)
      .then((data) => {
        if (active) setState({ loading: false, data, error: '' });
      })
      .catch((e) => {
        if (active && !isAbortError(e))
          setState({ loading: false, data: null, error: errorMessage(e) });
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [range, selectedCurrency, revision, retry]);
  function apply(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!draft.from || !draft.to || draft.from > draft.to) {
      setError('Choose an ordered start and end date.');
      return;
    }
    if (!/^[A-Z]{3}$/.test(currency.trim().toUpperCase())) {
      setError('Use a three-letter currency code.');
      return;
    }
    setError('');
    setRange({ ...draft });
    setSelectedCurrency(currency.trim().toUpperCase());
  }
  function choose(value: string) {
    if (value === 'custom') {
      setPreset(value);
      return;
    }
    if (isDatePreset(value)) {
      setPreset(value);
      setDraft(dateRange(value));
    }
  }
  const data = state.data;
  const trendMaximum = data
    ? data.trend.months
        .flatMap((m) => [m.totals.income, m.totals.expenses])
        .reduce((max, value) => (minor(value) > minor(max) ? value : max), '0.00')
    : '0.00';
  const drill = (filters: DrillFilters) =>
    onDrill({ ...range, currency: selectedCurrency, ...filters });
  const cash = (value: string) => money(value, selectedCurrency);
  return (
    <section className="dashboard" aria-label="Financial dashboard">
      <div className="page-heading">
        <div>
          <p className="eyebrow">THE PICTURE BEHIND YOUR NUMBERS</p>
          <h1>Your money, in view</h1>
          <p className="subtitle">A report of what you’ve recorded. Every number has a trail.</p>
        </div>
        <div className="heading-actions">
          <button onClick={onImport}>Import statement</button>
          <button className="primary" onClick={onAdd}>
            Add transaction
          </button>
        </div>
      </div>
      <form className="report-filters" onSubmit={apply}>
        <label>
          Period
          <select aria-label="Period" value={preset} onChange={(e) => choose(e.target.value)}>
            <option value="month">Current month</option>
            <option value="previous">Previous month</option>
            <option value="30">Last 30 days</option>
            <option value="90">Last 90 days</option>
            <option value="year">Current year</option>
            <option value="custom">Custom range</option>
          </select>
        </label>
        <label>
          Report from
          <input
            type="date"
            required
            value={draft.from}
            onChange={(e) => {
              setPreset('custom');
              setDraft({ ...draft, from: e.target.value });
            }}
          />
        </label>
        <label>
          Report to
          <input
            type="date"
            required
            value={draft.to}
            onChange={(e) => {
              setPreset('custom');
              setDraft({ ...draft, to: e.target.value });
            }}
          />
        </label>
        <label>
          Report currency
          <input
            maxLength={3}
            value={currency}
            onChange={(e) => setCurrency(e.target.value.toUpperCase())}
          />
        </label>
        <button type="submit">Update report</button>
      </form>
      <p className="report-period">
        {dateLabel(range.from)} – {dateLabel(range.to)} · {selectedCurrency} · Dates in{' '}
        {data?.overview.period.timeZone || 'Asia/Kolkata'}
      </p>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {state.loading && (
        <p role="status" className="state">
          Loading your reports…
        </p>
      )}
      {state.error && (
        <div role="alert" className="state error">
          <p>{state.error}</p>
          <button onClick={() => setRetry((n) => n + 1)}>Retry report</button>
        </div>
      )}
      {data && (
        <>
          {data.overview.totals.transactionCount === 0 && (
            <div className="ledger-summary">
              <p>
                No recorded transactions in this period. Add a transaction, upload a CSV, or choose
                another range.
              </p>
            </div>
          )}
          <div className="metric-grid">
            {(
              [
                ['income', 'Income'],
                ['expenses', 'Gross expenses'],
                ['netSavings', 'Net savings'],
                ['savingsRate', 'Savings rate'],
              ] as const
            ).map(([key, label]) => {
              const value = data.overview.totals[key],
                change = key === 'savingsRate' ? null : data.comparison.changes[key];
              return (
                <article
                  className={`metric ${value && minor(value) < 0n ? 'negative' : ''}`}
                  key={key}
                >
                  <h2>{label}</h2>
                  <strong>
                    {value === null
                      ? 'Not available'
                      : key === 'savingsRate'
                        ? `${value}%`
                        : cash(value)}
                  </strong>
                  <p>
                    {key === 'savingsRate'
                      ? value === null
                        ? 'No recorded income'
                        : `${data.comparison.savingsRate.percentagePointChange ?? '—'} percentage points vs previous period`
                      : `${change?.percentageChange == null ? 'No percentage baseline' : `${change.percentageChange}% vs previous period`}`}
                  </p>
                </article>
              );
            })}
          </div>
          <p className="report-definition">{data.overview.definition}</p>
          <p>
            Compared with {dateLabel(data.comparison.previous.period.from)} –{' '}
            {dateLabel(data.comparison.previous.period.to)} (
            {data.comparison.comparisonMode === 'PREVIOUS_CALENDAR_MONTHS'
              ? 'previous calendar months'
              : 'previous equal-length period'}
            ). Percent changes use the absolute prior value; zero baselines have no percentage.
          </p>
          <div className="report-grid">
            <article className="report-card">
              <h2>Spending by category</h2>
              <p>Gross expenses · Total {cash(data.expenses.totalAmount)}</p>
              {!data.expenses.categories.length && <p>No recorded expenses.</p>}
              <ul className="chart-list">
                {data.expenses.categories.map((c) => (
                  <li key={c.categoryId || 'none'}>
                    <button
                      className="chart-button"
                      onClick={() =>
                        drill({
                          type: 'EXPENSE',
                          ...(c.categoryId
                            ? { categoryId: c.categoryId }
                            : { uncategorised: 'true' }),
                        })
                      }
                    >
                      <span>
                        {c.categoryName}
                        {c.archived ? ' (archived)' : ''}
                      </span>
                      <strong>{cash(c.amount)}</strong>
                      <span className="bar-track">
                        <span
                          style={{ width: `${barWidth(c.amount, data.expenses.totalAmount)}%` }}
                        />
                      </span>
                      <span>
                        {c.count} transactions · {c.percentage ?? '—'}%
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
              <p className="footnote">
                Category total: {cash(sumMoney(data.expenses.categories.map((c) => c.amount)))}.
                Select a category to inspect its transactions.
              </p>
            </article>
            <article className="report-card">
              <h2>Income and expenses by month</h2>
              <p>Selected dates only; empty months stay visible. All months share one bar scale.</p>
              <div className="trend-scroll">
                <table>
                  <caption className="sr-only">
                    Monthly exact income and gross expenses, with relative bars
                  </caption>
                  <thead>
                    <tr>
                      <th>Month</th>
                      <th>Income</th>
                      <th>Expenses</th>
                    </tr>
                  </thead>
                  <tbody>
                    {data.trend.months.map((m) => {
                      return (
                        <tr key={m.month}>
                          <th scope="row">{m.month}</th>
                          {(['income', 'expenses'] as const).map((key) => (
                            <td key={key}>
                              <button
                                className="chart-button"
                                onClick={() =>
                                  drill({
                                    from: m.period.from,
                                    to: m.period.to,
                                    type: key === 'income' ? 'INCOME' : 'EXPENSE',
                                  })
                                }
                              >
                                {cash(m.totals[key])}
                                <span className={`bar-track ${key}`}>
                                  <span
                                    style={{ width: `${barWidth(m.totals[key], trendMaximum)}%` }}
                                  />
                                </span>
                              </button>
                            </td>
                          ))}
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              <p className="footnote">
                Period income {cash(sumMoney(data.trend.months.map((m) => m.totals.income)))} ·
                expenses {cash(sumMoney(data.trend.months.map((m) => m.totals.expenses)))}
              </p>
            </article>
            <article className="report-card">
              <h2>Top merchants</h2>
              <ul className="chart-list">
                {data.merchants.merchants.map((m) => (
                  <li key={m.merchantKey ?? 'none'}>
                    <button
                      className="chart-button"
                      onClick={() =>
                        drill({
                          type: 'EXPENSE',
                          ...(m.merchantKey
                            ? { merchant: m.merchantKey, merchantExact: 'true' }
                            : { merchantMissing: 'true' }),
                        })
                      }
                    >
                      <span>{m.merchantName}</span>
                      <strong>{cash(m.amount)}</strong>
                      <span>{m.count} expenses</span>
                    </button>
                  </li>
                ))}
              </ul>
              {!data.merchants.merchants.length && <p>No merchants in this period.</p>}
              <p>
                Other merchants: {cash(data.merchants.remainderAmount)} ·{' '}
                {data.merchants.remainderCount} expenses
              </p>
            </article>
            <article className="report-card">
              <h2>Income sources by category</h2>
              <ul className="chart-list">
                {data.income.categories.map((c) => (
                  <li key={c.categoryId ?? 'none'}>
                    <button
                      className="chart-button"
                      onClick={() =>
                        drill({
                          type: 'INCOME',
                          ...(c.categoryId
                            ? { categoryId: c.categoryId }
                            : { uncategorised: 'true' }),
                        })
                      }
                    >
                      <span>{c.categoryName}</span>
                      <strong>{cash(c.amount)}</strong>
                      <span>{c.count} transactions</span>
                    </button>
                  </li>
                ))}
              </ul>
              <p>Total {cash(data.income.totalAmount)}</p>
            </article>
            <article className="report-card">
              <h2>Largest expenses</h2>
              <ul className="chart-list">
                {data.top.transactions.map((t) => (
                  <li key={t.id}>
                    <span>
                      {dateLabel(t.date)} · {t.description}
                    </span>
                    <strong>{cash(t.amount)}</strong>
                  </li>
                ))}
              </ul>
              <p>
                Remaining {data.top.remainderCount} expenses: {cash(data.top.remainderAmount)}
              </p>
            </article>
            <article className="report-card">
              <h2>Recent transactions</h2>
              <ul className="chart-list">
                {data.recent.content.map((t) => (
                  <li key={t.id}>
                    <span>
                      {dateLabel(t.transactionDate)} · {t.description}
                      <small>{t.type}</small>
                    </span>
                    <strong>{cash(t.amount)}</strong>
                  </li>
                ))}
              </ul>
              <button onClick={() => drill({})}>View period transactions</button>
            </article>
          </div>
          <article className="report-card">
            <h2>Classification review</h2>
            <p>
              {data.review.pendingCount} pending transactions. Overlapping groups below must not be
              added together.
            </p>
            <div className="heading-actions">
              <button onClick={() => drill({ needsReview: 'true' })}>
                Needs review: {data.review.needsReviewCount}
              </button>
              <button onClick={() => drill({ uncategorised: 'true' })}>
                Uncategorised: {data.review.uncategorisedCount}
              </button>
              <button onClick={() => drill({ type: 'UNKNOWN' })}>
                Unknown type: {data.review.unknownCount}
              </button>
            </div>
            <p>{data.review.definition}</p>
          </article>
          <article className="report-card">
            <h2>What this report covers</h2>
            <p>
              {data.overview.coverage.observedTransactionDays} observed days out of{' '}
              {data.overview.coverage.calendarDays} calendar days ·{' '}
              {data.overview.coverage.manualTransactions} manual records ·{' '}
              {data.overview.coverage.csvTransactions} imported records.
            </p>
            <p>
              Refunds {cash(data.overview.totals.refunds)} · Transfers{' '}
              {cash(data.overview.totals.transfers)} · Reversals{' '}
              {cash(data.overview.totals.reversals)} · Unknown{' '}
              {cash(data.overview.totals.unknownAmount)}
            </p>
            <ul>
              {data.overview.coverage.warnings.map((w, i) => (
                <li key={i}>{w}</li>
              ))}
            </ul>
            <p>{data.overview.refundAdjustmentNotice}</p>
          </article>
        </>
      )}
    </section>
  );
}
