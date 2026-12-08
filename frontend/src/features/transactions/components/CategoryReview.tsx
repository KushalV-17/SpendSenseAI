import type { FormEvent } from 'react';
import type {
  Category,
  Transaction,
  Suggestion,
  SuggestionResponse,
} from '../../../shared/types/ledger';
interface Props {
  transaction: Transaction;
  categories: Category[];
  onClose: () => void;
  onUpdated: (message: string) => void;
}
import { useState } from 'react';
import { request, errorMessage } from '../../../shared/api/client';
import { Modal } from '../../../shared/ui/Modal';
export default function CategoryReview({ transaction, categories, onClose, onUpdated }: Props) {
  const [suggestion, setSuggestion] = useState<Suggestion | null>(null),
    [suggestionMessage, setSuggestionMessage] = useState('');
  const [merchant, setMerchant] = useState(transaction.merchant || '');
  const [categoryId, setCategoryId] = useState(transaction.categoryId || '');
  const [saveRule, setSaveRule] = useState(false),
    [overrideManual, setOverrideManual] = useState(false);
  const [busy, setBusy] = useState(false),
    [error, setError] = useState('');
  const available = categories.filter(
    (c) =>
      !['INCOME', 'EXPENSE'].includes(transaction.type) ||
      c.type === 'BOTH' ||
      c.type === transaction.type,
  );
  async function correct(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await request(`/transactions/${transaction.id}/category`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ categoryId: categoryId || null, merchant, saveRule }),
      });
      onUpdated('Category correction saved.');
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function suggest() {
    setBusy(true);
    setError('');
    setSuggestion(null);
    setSuggestionMessage('');
    try {
      const data = await request<SuggestionResponse>(
        `/transactions/${transaction.id}/ai-suggestion`,
        { method: 'POST' },
      );
      setSuggestion(data.suggestion);
      setSuggestionMessage(data.message);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function rerun() {
    setBusy(true);
    setError('');
    try {
      await request(`/transactions/${transaction.id}/recategorise`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ overrideManual }),
      });
      onUpdated(
        'Rules evaluated. Manually confirmed categories remain protected unless explicitly unlocked.',
      );
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <Modal title="Review transaction" onClose={onClose} busy={busy}>
      <p className="hint">Raw description · {transaction.type}</p>
      <pre className="raw-description">{transaction.description}</pre>
      <p className="hint">
        Source: {transaction.categorisationSource || 'UNRESOLVED'}
        {transaction.categorisationConfidence != null
          ? ` · Confidence ${Math.round(Number(transaction.categorisationConfidence) * 100)}%`
          : ''}
      </p>
      {transaction.manualLocked && (
        <p className="import-banner">
          This category is manually confirmed and protected from automatic rules.
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      <form onSubmit={correct}>
        <fieldset className="form-grid" disabled={busy}>
          <label className="full">
            Merchant
            <input
              value={merchant}
              onChange={(e) => {
                setMerchant(e.target.value);
                if (!e.target.value.trim()) setSaveRule(false);
              }}
              maxLength={255}
              placeholder="Correct the merchant name"
            />
          </label>
          <label className="full">
            Correct category
            <select
              value={categoryId}
              onChange={(e) => {
                setCategoryId(e.target.value);
                if (!e.target.value) setSaveRule(false);
              }}
            >
              <option value="">Leave unresolved</option>
              {available.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
              {categoryId && !available.some((c) => c.id === categoryId) && (
                <option value={categoryId}>Unavailable category — choose another</option>
              )}
            </select>
          </label>
        </fieldset>
        <label className="check-label">
          <input
            type="checkbox"
            disabled={busy || !categoryId || !merchant.trim()}
            checked={saveRule}
            onChange={(e) => setSaveRule(e.target.checked)}
          />
          Save a reusable rule for this merchant and transaction type
        </label>
        <p className="hint">
          A correction confirms this category for this transaction. A reusable rule remembers the
          original detected merchant and applies your corrected name/category to later matching{' '}
          {transaction.type.toLowerCase()} transactions; it does not change earlier manual
          selections.
        </p>
        <div className="modal-actions">
          <button type="button" disabled={busy} onClick={onClose}>
            Cancel
          </button>
          <button className="primary" disabled={busy}>
            {busy ? 'Saving…' : 'Save correction'}
          </button>
        </div>
      </form>
      <div className="rerun-rules">
        <h3>Optional category suggestion</h3>
        <p className="hint">
          Disabled by default. The synthetic mock makes no external calls. A suggestion never
          changes the ledger until you save a correction.
        </p>
        <button type="button" disabled={busy || transaction.manualLocked} onClick={suggest}>
          Request optional suggestion
        </button>
        {suggestionMessage && <p role="status">{suggestionMessage}</p>}
        {suggestion && (
          <div className="import-banner">
            <strong>{suggestion.categoryName}</strong>
            <p>
              {suggestion.reason} · Confidence {suggestion.confidence}
            </p>
            <button
              type="button"
              disabled={busy}
              onClick={() => {
                setCategoryId(suggestion.categoryId);
                setSuggestion(null);
                setSuggestionMessage(
                  'Suggestion copied to the category field. Review it, then Save correction to apply.',
                );
              }}
            >
              Use suggestion in form
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={() => {
                setSuggestion(null);
                setSuggestionMessage('Suggestion dismissed. Nothing was changed.');
              }}
            >
              Reject suggestion
            </button>
          </div>
        )}
      </div>
      <div className="rerun-rules">
        <h3>Re-evaluate automatic rules</h3>
        <p className="hint">
          This uses saved rules, exact synthetic aliases and safe synthetic keywords. Unsaved edits
          above are not applied.
        </p>
        {transaction.manualLocked && (
          <label className="check-label">
            <input
              type="checkbox"
              disabled={busy}
              checked={overrideManual}
              onChange={(e) => setOverrideManual(e.target.checked)}
            />
            Allow replacing this manually confirmed category
          </label>
        )}
        <button type="button" disabled={busy} onClick={rerun}>
          Re-run automatic rules
        </button>
      </div>
    </Modal>
  );
}
