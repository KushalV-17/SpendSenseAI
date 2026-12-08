import type { MerchantRule } from '../../../shared/types/ledger';
import { useEffect, useState } from 'react';
import { request, errorMessage, isAbortError } from '../../../shared/api/client';
import { Modal } from '../../../shared/ui/Modal';
export default function MerchantRules({ onClose }: { onClose: () => void }) {
  const [rules, setRules] = useState<MerchantRule[] | null>(null),
    [error, setError] = useState(''),
    [retry, setRetry] = useState(0);
  const [confirmId, setConfirmId] = useState<string | null>(null),
    [busy, setBusy] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setError('');
    setRules(null);
    request<MerchantRule[]>('/merchant-rules', { signal: controller.signal })
      .then((data) => {
        if (active) setRules(data);
      })
      .catch((e) => {
        if (active && !isAbortError(e)) setError(errorMessage(e));
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [retry]);
  async function remove(id: string) {
    setBusy(true);
    setError('');
    try {
      await request(`/merchant-rules/${id}`, { method: 'DELETE' });
      setRules((current) => current?.filter((r) => r.id !== id) ?? null);
      setConfirmId(null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Modal title="Your merchant rules" onClose={onClose} busy={busy} wide>
      <p className="hint">
        Create or update a rule by reviewing a transaction and saving its merchant/category
        correction. Rules are scoped to this account owner and exact transaction type. Removing a
        rule affects future categorisation; existing transactions stay as they are.
      </p>
      {error && (
        <div className="error" role="alert">
          {error}
          <button onClick={() => setRetry((n) => n + 1)} disabled={busy}>
            Retry rules
          </button>
        </div>
      )}
      {rules === null && !error && <p role="status">Loading merchant rules…</p>}
      {rules?.length === 0 && <p>No reusable merchant rules yet.</p>}
      {!!rules?.length && (
        <div className="table-scroll import-table">
          <table>
            <thead>
              <tr>
                <th>Matches</th>
                <th>Merchant</th>
                <th>Type</th>
                <th>Category</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {rules.map((r) => (
                <tr key={r.id}>
                  <td>{r.matchMerchant || r.merchant}</td>
                  <td>{r.merchant}</td>
                  <td>{r.type}</td>
                  <td>{r.categoryName}</td>
                  <td>
                    {confirmId === r.id ? (
                      <div className="row-actions">
                        <button disabled={busy} className="danger" onClick={() => remove(r.id)}>
                          Confirm removal
                        </button>
                        <button disabled={busy} onClick={() => setConfirmId(null)}>
                          Cancel removal
                        </button>
                      </div>
                    ) : (
                      <button
                        disabled={busy}
                        className="text-button danger-text"
                        onClick={() => setConfirmId(r.id)}
                        aria-label={`Remove rule for ${r.merchant}`}
                      >
                        Remove rule
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <div className="modal-actions">
        <button disabled={busy} onClick={onClose}>
          Close rules
        </button>
      </div>
    </Modal>
  );
}
