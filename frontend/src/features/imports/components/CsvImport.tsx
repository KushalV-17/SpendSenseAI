import { suggestBankMapping } from '../lib/mapping';
import type { FormEvent } from 'react';
import type {
  CsvMapping,
  CsvMappingResponse,
  CsvPreview,
  ImportResult,
  ImportBatch,
  DuplicateDecision,
} from '../types';
interface Props {
  onClose: () => void;
  onImported?: (result: ImportResult) => void;
  importId?: string | null;
}
import { useState, useEffect } from 'react';
import { request, errorMessage, isAbortError, errorStatus } from '../../../shared/api/client';
import { money } from '../../../shared/lib/money';
import { dateLabel } from '../../../shared/lib/dates';
import { Modal } from '../../../shared/ui/Modal';

const BLANK_MAPPING: CsvMapping = {
  dateColumn: '',
  descriptionColumn: '',
  debitColumn: '',
  creditColumn: '',
  amountColumn: '',
  balanceColumn: '',
  referenceColumn: '',
  dateFormat: 'dd/MM/yyyy',
  accountLabel: '',
};
function restoreMapping(mapping: CsvMappingResponse | null): CsvMapping {
  const result = { ...BLANK_MAPPING };
  if (mapping)
    for (const key of Object.keys(result) as (keyof CsvMapping)[]) result[key] = mapping[key] ?? '';
  return result;
}
export default function CsvImport({ onClose, onImported = () => {}, importId = null }: Props) {
  const [result, setResult] = useState<ImportResult | null>(null);
  const [key, setKey] = useState(() => crypto.randomUUID());
  const [decisions, setDecisions] = useState<Record<number, DuplicateDecision>>({});
  const [acknowledgeReview, setAcknowledgeReview] = useState(false);
  const [acceptRejectedRows, setAcceptRejectedRows] = useState(false);
  useEffect(() => {
    if (!importId) return;
    let active = true;
    const controller = new AbortController();
    setBusy(true);
    request<CsvPreview>(`/imports/${importId}/preview`, { signal: controller.signal })
      .then((data) => {
        if (!active) return;
        setSession(data);
        setPreview(data.status === 'PREVIEWED' ? data : null);
        setMapping(restoreMapping(data.mapping));
      })
      .catch((e) => {
        if (active && !isAbortError(e)) setError(errorMessage(e));
      })
      .finally(() => {
        if (active) setBusy(false);
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [importId]);
  const [file, setFile] = useState<File | null>(null);
  const [session, setSession] = useState<CsvPreview | null>(null);
  const [mapping, setMapping] = useState(BLANK_MAPPING);
  const [preview, setPreview] = useState<CsvPreview | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  async function upload(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError('');
    if (!file || !/\.(csv|xls)$/i.test(file.name)) {
      setError('Choose a .csv or .xls file.');
      return;
    }
    if (file.size > 1024 * 1024) {
      setError('Statement files must be at most 1 MiB.');
      return;
    }
    setBusy(true);
    try {
      const form = new FormData();
      form.append('file', file);
      const uploaded = await request<CsvPreview>('/imports', { method: 'POST', body: form });
      setSession(uploaded);
      const suggested = suggestBankMapping(uploaded.headers, uploaded.sampleRows);
      if (suggested) setMapping((current) => ({ ...current, ...suggested }));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function map(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!session) return;
    setBusy(true);
    setError('');
    try {
      const result = await request<CsvPreview>(`/imports/${session.importId}/mapping`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(mapping),
      });
      setPreview(result);
      setPage(0);
      setStatus('');
      setKey(crypto.randomUUID());
      setDecisions({});
      setAcknowledgeReview(false);
      setAcceptRejectedRows(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function close() {
    if (!session || result) {
      onClose();
      return;
    }
    setBusy(true);
    setError('');
    try {
      await request(`/imports/${session.importId}`, { method: 'DELETE' });
      onClose();
    } catch (e) {
      if (errorStatus(e) === 404) onClose();
      else
        setError(
          'Could not discard this preview. Retry, or keep it in import history to resume later.',
        );
    } finally {
      setBusy(false);
    }
  }
  async function confirm() {
    if (!session || !preview) return;
    setBusy(true);
    setError('');
    try {
      const confirmed = await request<ImportResult>(`/imports/${session.importId}/confirm`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          idempotencyKey: key,
          previewVersion: preview.previewVersion,
          acknowledgeReview,
          acceptRejectedRows,
          decisions,
        }),
      });
      setResult(confirmed);
      onImported(confirmed);
    } catch (e) {
      // If the response was lost after commit, the durable batch result resolves the uncertain outcome.
      try {
        const batch = await request<ImportBatch>(`/imports/${session.importId}`);
        if (batch.status === 'CONFIRMED' && batch.result) {
          setResult(batch.result);
          onImported(batch.result);
        } else if (errorStatus(e) === 409) {
          const latest = await request<CsvPreview>(`/imports/${session.importId}/preview`);
          setSession(latest);
          setPreview(latest.status === 'PREVIEWED' ? latest : null);
          setMapping(restoreMapping(latest.mapping));
          setDecisions({});
          setAcknowledgeReview(false);
          setAcceptRejectedRows(false);
          setPage(0);
          setStatus('');
          setKey(crypto.randomUUID());
          setError(
            `${errorMessage(e)} Latest preview loaded; review the rows and confirm your choices again.`,
          );
        } else setError(errorMessage(e));
      } catch {
        setError(errorMessage(e));
      }
    } finally {
      setBusy(false);
    }
  }
  function change(name: keyof CsvMapping, value: string) {
    setMapping((m) => ({
      ...m,
      [name]: value,
      ...(name === 'amountColumn' && value ? { debitColumn: '', creditColumn: '' } : {}),
      ...(['debitColumn', 'creditColumn'].includes(name) && value ? { amountColumn: '' } : {}),
    }));
    setPreview(null);
  }
  const select = (name: keyof CsvMapping, label: string, required = false) => (
    <label>
      {label}
      <select
        name={name}
        value={mapping[name]}
        required={required}
        onChange={(e) => change(name, e.target.value)}
      >
        <option value="">{required ? 'Select a column' : 'Not mapped'}</option>
        {session?.headers.map((h) => (
          <option key={h}>{h}</option>
        ))}
      </select>
    </label>
  );
  const rows = preview?.rows.filter((row) => !status || row.status === status) || [];
  return (
    <Modal
      title={result ? 'Import complete' : 'Preview and import a statement'}
      onClose={close}
      busy={busy}
      wide
    >
      <p className="import-banner">
        Uploading and mapping do not change your ledger. Transactions are saved only after you
        explicitly confirm. Use a synthetic statement while exploring.
      </p>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {result && (
        <section aria-label="Import result">
          <div className="import-summary" role="status">
            <strong>{result.inserted} inserted</strong>
            <span>{result.skipped} skipped</span>
            <span>{result.rejected} rejected</span>
            <span>{result.reviewRequired} require review</span>
          </div>
          <p>
            The result is saved in import history. Repeating this confirmation does not insert
            transactions again. Review-required rows remain flagged in your ledger; documented rules
            may categorise known merchants.
          </p>
          <div className="modal-actions">
            <button className="primary" onClick={onClose}>
              Done
            </button>
          </div>
        </section>
      )}
      {!session && !result && (
        <form onSubmit={upload}>
          <label>
            Statement file
            <input
              type="file"
              accept=".csv,.xls,text/csv,application/vnd.ms-excel"
              disabled={busy}
              onChange={(e) => {
                setFile(e.target.files?.[0] ?? null);
                setError('');
              }}
            />
          </label>
          <p>
            <a className="sample-link" href="/examples/synthetic-bank.csv" download>
              Download a synthetic sample CSV
            </a>
            {' · '}
            <a className="sample-link" href="/examples/synthetic-bank.xls" download>
              Download a synthetic sample XLS
            </a>
            {' · '}
            <a className="sample-link" href="/examples/synthetic-bank-report.xls" download>
              Download a synthetic bank-report XLS
            </a>
          </p>
          <p className="hint">
            CSV: UTF-8 (with optional BOM), comma-separated. XLS: one visible data sheet. Plain
            tables use first-row headers; the supported bank-report profile detects its transaction
            table below account information and joins wrapped remarks. Up to 1 MiB / 2,000 rows / 50
            columns. Quoted CSV commas and multiline fields are supported. Excel date cells become
            YYYY-MM-DD; choose yyyy-MM-dd when mapping those dates. Keep long reference IDs and
            large amounts as text to preserve precision. XLSX and HTML files renamed to XLS are not
            supported.
          </p>
          <div className="modal-actions">
            <button type="button" disabled={busy} onClick={close}>
              Cancel
            </button>
            <button className="primary" disabled={busy}>
              {busy ? 'Uploading…' : 'Upload for preview'}
            </button>
          </div>
        </form>
      )}
      {session && !result && (
        <>
          <p className="hint">
            {session.summary.totalRows} rows detected · Session expires{' '}
            {new Date(session.expiresAt).toLocaleTimeString('en-IN', {
              hour: '2-digit',
              minute: '2-digit',
            })}
            . Unconfirmed previews survive restarts and expire after 30 minutes.
          </p>
          <details>
            <summary>View original sample (first 5 rows)</summary>
            <div className="table-scroll import-table">
              <table>
                <thead>
                  <tr>
                    {session?.headers.map((h) => (
                      <th key={h}>{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {session.sampleRows.map((r, i) => (
                    <tr key={i}>
                      {r.map((c, j) => (
                        <td key={j}>{c}</td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </details>
          <form onSubmit={map}>
            <fieldset className="form-grid mapping-grid" disabled={busy}>
              <legend>Map your columns</legend>
              <label>
                Account label
                <input
                  value={mapping.accountLabel || ''}
                  maxLength={120}
                  required
                  placeholder="e.g. Savings · Example Bank"
                  onChange={(e) => change('accountLabel', e.target.value)}
                />
              </label>
              {select('dateColumn', 'Date column', true)}
              {select('descriptionColumn', 'Description column', true)}
              {select('debitColumn', 'Debit / withdrawal column')}
              {select('creditColumn', 'Credit / deposit column')}
              {select('amountColumn', 'Signed amount column')}
              {select('balanceColumn', 'Balance column (optional)')}
              {select('referenceColumn', 'Reference column (optional)')}
              <label>
                Date format
                <select
                  value={mapping.dateFormat}
                  onChange={(e) => change('dateFormat', e.target.value)}
                >
                  {['dd/MM/yyyy', 'dd-MM-yyyy', 'yyyy-MM-dd', 'dd/MM/yy', 'dd-MM-yy'].map((f) => (
                    <option key={f}>{f}</option>
                  ))}
                </select>
              </label>
            </fieldset>
            <p className="hint">
              Use a distinct account label for each bank/account; map reference only to a bank
              transaction ID. Choose debit/credit columns OR a signed amount column. Signed amounts
              infer negative = expense, positive = income and require review. Two-digit years mean
              2000–2099. INR decimals support Indian/Western comma grouping, currency prefixes and
              parentheses for negative values.
            </p>
            <div className="modal-actions">
              <button type="button" disabled={busy} onClick={close}>
                Cancel preview
              </button>
              <button type="button" disabled={busy} onClick={onClose}>
                Keep draft for later
              </button>
              <button className="primary" disabled={busy}>
                {busy ? 'Validating…' : 'Validate mapping'}
              </button>
            </div>
          </form>
          {preview && (
            <section aria-label="Statement preview results">
              <div className="import-summary" role="status">
                <strong>{preview.summary.totalRows} total</strong>
                <span>{preview.summary.validRows} valid</span>
                <span>{preview.summary.invalidRows} invalid</span>
                <span>{preview.summary.possibleDuplicates} duplicate candidates</span>
                <span>{preview.summary.needsReview} need review</span>
              </div>
              <p className="hint">
                Exact known duplicates will be skipped. Ambiguous same-account matches require an
                explicit IMPORT or SKIP decision. A valid preview row has passed parsing, not
                categorisation.
              </p>
              <label className="preview-filter">
                Show rows
                <select
                  value={status}
                  onChange={(e) => {
                    setStatus(e.target.value);
                    setPage(0);
                  }}
                >
                  <option value="">All rows</option>
                  {[
                    'VALID',
                    'INVALID',
                    'EXACT_DUPLICATE',
                    'DUPLICATE_CANDIDATE',
                    'NEEDS_REVIEW',
                  ].map((s) => (
                    <option key={s}>{s}</option>
                  ))}
                </select>
              </label>
              <div className="table-scroll import-table">
                <table>
                  <thead>
                    <tr>
                      <th>Statement row</th>
                      <th>Date</th>
                      <th>Description</th>
                      <th>Amount (INR)</th>
                      <th>Type</th>
                      <th>Balance (INR)</th>
                      <th>Reference</th>
                      <th>Status / messages</th>
                    </tr>
                  </thead>
                  <tbody>
                    {rows.slice(page * 50, (page + 1) * 50).map((r) => (
                      <tr key={r.rowNumber}>
                        <td>{r.rowNumber}</td>
                        <td>{r.date ? dateLabel(r.date) : '—'}</td>
                        <td>{r.description || '—'}</td>
                        <td>{r.amount != null ? money(r.amount) : '—'}</td>
                        <td>{r.type || '—'}</td>
                        <td>{r.balance != null ? money(r.balance) : '—'}</td>
                        <td>{r.reference || '—'}</td>
                        <td>
                          <strong>{r.status}</strong>
                          {r.messages.map((m, i) => (
                            <p key={i}>{m}</p>
                          ))}
                          {r.status === 'DUPLICATE_CANDIDATE' && (
                            <label>
                              Decision for row {r.rowNumber}
                              <select
                                disabled={busy}
                                value={decisions[r.rowNumber] || ''}
                                onChange={(e) =>
                                  setDecisions((d) => {
                                    const next = { ...d };
                                    const value = e.target.value;
                                    if (value === 'IMPORT' || value === 'SKIP')
                                      next[r.rowNumber] = value;
                                    else delete next[r.rowNumber];
                                    return next;
                                  })
                                }
                              >
                                <option value="">Choose a decision</option>
                                <option value="SKIP">Skip this row</option>
                                <option value="IMPORT">Import as a separate transaction</option>
                              </select>
                            </label>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {!rows.length && <p>No rows match this status.</p>}
              <div className="pagination">
                <span>
                  {rows.length
                    ? `${page * 50 + 1}–${Math.min(rows.length, (page + 1) * 50)} of ${rows.length}`
                    : '0 rows'}
                </span>
                <div>
                  <button disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                    Previous rows
                  </button>
                  <button
                    disabled={(page + 1) * 50 >= rows.length}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Next rows
                  </button>
                </div>
              </div>
              <fieldset className="confirmation" disabled={busy}>
                <legend>Confirm import</legend>
                <label>
                  <input
                    type="checkbox"
                    checked={acknowledgeReview}
                    onChange={(e) => setAcknowledgeReview(e.target.checked)}
                  />
                  I reviewed the inferred income/expense types and will review uncategorised
                  transactions.
                </label>
                {preview.summary.invalidRows > 0 && (
                  <label>
                    <input
                      type="checkbox"
                      checked={acceptRejectedRows}
                      onChange={(e) => setAcceptRejectedRows(e.target.checked)}
                    />
                    Reject the {preview.summary.invalidRows} invalid rows and import only eligible
                    rows.
                  </label>
                )}
                <p className="hint">
                  All chosen rows are committed together. Exact duplicates are always skipped.
                  Ambiguous rows need a decision in the table (including rows hidden by the current
                  filter).
                </p>
                <button
                  className="primary"
                  type="button"
                  onClick={confirm}
                  disabled={
                    !acknowledgeReview ||
                    (preview.summary.invalidRows > 0 && !acceptRejectedRows) ||
                    preview.rows.some(
                      (r) => r.status === 'DUPLICATE_CANDIDATE' && !decisions[r.rowNumber],
                    )
                  }
                >
                  {busy ? 'Importing…' : 'Confirm import'}
                </button>
              </fieldset>
            </section>
          )}
        </>
      )}
    </Modal>
  );
}
