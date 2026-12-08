import type { FormEvent } from 'react';
import type { DataStatus, LedgerExport } from '../types';
import { useEffect, useState } from 'react';
import { request, errorMessage, isAbortError } from '../../../shared/api/client';
import { Modal } from '../../../shared/ui/Modal';

export default function DataManagement({
  onClose,
  onReset,
}: {
  onClose: () => void;
  onReset: () => void;
}) {
  const [status, setStatus] = useState<DataStatus | null>(null),
    [error, setError] = useState(''),
    [notice, setNotice] = useState(''),
    [busy, setBusy] = useState(false);
  const [from, setFrom] = useState(''),
    [to, setTo] = useState(''),
    [backup, setBackup] = useState(false),
    [confirmation, setConfirmation] = useState('');
  useEffect(() => {
    let active = true;
    const controller = new AbortController();
    request<DataStatus>('/data/status', { signal: controller.signal })
      .then((data) => {
        if (active) setStatus(data);
      })
      .catch((e) => {
        if (active && !isAbortError(e)) setError(errorMessage(e));
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, []);
  async function download() {
    if (!!from != !!to || (from && from > to)) {
      setError('Choose both ordered dates, or leave both empty for the whole ledger.');
      return;
    }
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const data = await request<LedgerExport>(
        `/data/export${from ? `?${new URLSearchParams({ from, to })}` : ''}`,
      );
      const url = URL.createObjectURL(
        new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }),
      );
      const link = document.createElement('a');
      link.href = url;
      link.download = 'spendsense-ledger.json';
      document.body.append(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      setNotice(
        'Ledger export downloaded. This is not a full database backup. Store it privately.',
      );
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function reset(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await request('/data/reset', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ backupConfirmed: backup, confirmation }),
      });
      onReset();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Modal title="Your data" onClose={onClose} busy={busy}>
      <p>
        Download your ledger or intentionally clear your local workspace. Financial records and
        exports contain private information. Your configured PostgreSQL database may be hosted on
        Neon.
      </p>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {notice && <p role="status">{notice}</p>}
      <h3>Export ledger</h3>
      <p className="hint">
        Leave dates empty for all records. JSON preserves exact decimal amounts. Up to 25,000
        records per download; use smaller date ranges for larger ledgers. This excludes import
        receipts and rules. Back up the database separately before reset.
      </p>
      <div className="form-grid">
        <label>
          Export from
          <input
            type="date"
            value={from}
            onChange={(e) => setFrom(e.target.value)}
            disabled={busy}
          />
        </label>
        <label>
          Export to
          <input type="date" value={to} onChange={(e) => setTo(e.target.value)} disabled={busy} />
        </label>
      </div>
      <p>
        <button disabled={busy} onClick={download}>
          Download ledger JSON
        </button>
      </p>
      <div className="rerun-rules">
        <h3>Reset workspace</h3>
        {!status ? (
          <p>Reset controls unavailable until status loads.</p>
        ) : (
          <>
            <p>
              {status.transactions} transactions · {status.imports} import batches · {status.rules}{' '}
              merchant rules · {status.customCategories} custom categories
            </p>
            {!status.resetEnabled ? (
              <p className="hint">
                Reset is disabled. See the local release guide for database backup and deliberate
                opt-in.
              </p>
            ) : (
              <form onSubmit={reset}>
                <p className="error">
                  This permanently deletes all of your transactions, import history/receipts,
                  merchant rules and custom categories from the configured database, including Neon
                  if configured. The local account, shared categories and other owners are
                  preserved. Re-importing a previously confirmed file may create transactions again
                  after receipts are deleted.
                </p>
                <label className="check-label">
                  <input
                    type="checkbox"
                    checked={backup}
                    onChange={(e) => setBackup(e.target.checked)}
                    disabled={busy}
                  />
                  I have backed up the configured database and verified I can restore it
                </label>
                <label>
                  Type DELETE MY LOCAL DATA
                  <input
                    value={confirmation}
                    onChange={(e) => setConfirmation(e.target.value)}
                    disabled={busy}
                    autoComplete="off"
                  />
                </label>
                <p>
                  <button
                    className="danger"
                    disabled={busy || !backup || confirmation !== 'DELETE MY LOCAL DATA'}
                  >
                    Permanently reset my workspace
                  </button>
                </p>
              </form>
            )}
          </>
        )}
      </div>
      <div className="modal-actions">
        <button disabled={busy} onClick={onClose}>
          Close data settings
        </button>
      </div>
    </Modal>
  );
}
