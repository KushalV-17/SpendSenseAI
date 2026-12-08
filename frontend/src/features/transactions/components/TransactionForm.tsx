import { TRANSACTION_TYPES } from '../constants';
import type { ChangeEvent, FormEvent, InputHTMLAttributes } from 'react';
import type { Category, Transaction, TransactionValues } from '../../../shared/types/ledger';
import { Modal } from '../../../shared/ui/Modal';
import { ApiError, errorMessage } from '../../../shared/api/client';
import { useState } from 'react';
import { today } from '../../../shared/lib/dates';
import { validAmount } from '../lib/form';
interface Props {
  transaction?: Transaction | null;
  categories: Category[];
  onSave: (values: TransactionValues) => Promise<void>;
  onClose: () => void;
}
export default function TransactionForm({ transaction, categories, onSave, onClose }: Props) {
  const [values, setValues] = useState<TransactionValues>(() => ({
    transactionDate: transaction?.transactionDate || today(),
    amount: String(transaction?.amount ?? ''),
    type: transaction?.type || 'EXPENSE',
    description: transaction?.description || '',
    merchant: transaction?.merchant || '',
    categoryId: transaction?.categoryId || '',
    accountLabel: transaction?.accountLabel || '',
    notes: transaction?.notes || '',
  }));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [failure, setFailure] = useState('');
  const [busy, setBusy] = useState(false);
  const available = categories.filter(
    (c) =>
      !['INCOME', 'EXPENSE'].includes(values.type) || c.type === 'BOTH' || c.type === values.type,
  );
  const change = (e: ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>) => {
    const { name, value } = e.target;
    if (name === 'type') {
      const selected = TRANSACTION_TYPES.find((type) => type === value);
      if (selected) setValues((v) => ({ ...v, type: selected, categoryId: '' }));
      return;
    }
    if (
      name === 'transactionDate' ||
      name === 'amount' ||
      name === 'description' ||
      name === 'merchant' ||
      name === 'categoryId' ||
      name === 'accountLabel' ||
      name === 'notes'
    ) {
      setValues((v) => ({ ...v, [name]: value }));
    }
  };
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const next: Record<string, string> = {};
    if (!validAmount(values.amount))
      next.amount =
        'Enter a positive amount with up to 2 decimal places (maximum 16 whole digits).';
    if (!values.description.trim()) next.description = 'Enter a description.';
    if (!/^\d{4}-\d{2}-\d{2}$/.test(values.transactionDate))
      next.transactionDate = 'Choose a valid date.';
    setErrors(next);
    setFailure('');
    if (Object.keys(next).length) return;
    setBusy(true);
    try {
      await onSave(values);
    } catch (error) {
      setFailure(errorMessage(error));
      setErrors(error instanceof ApiError ? error.fields : {});
      setBusy(false);
    }
  }
  const input = (
    name: keyof TransactionValues,
    label: string,
    props: InputHTMLAttributes<HTMLInputElement> = {},
  ) => (
    <label>
      {label}
      <input
        name={name}
        value={values[name]}
        onChange={change}
        aria-invalid={!!errors[name]}
        aria-describedby={errors[name] ? `${name}-error` : undefined}
        {...props}
      />
      {errors[name] && (
        <span className="field-error" id={`${name}-error`}>
          {errors[name]}
        </span>
      )}
    </label>
  );
  return (
    <Modal
      title={transaction ? 'Edit transaction' : 'Add transaction'}
      onClose={onClose}
      busy={busy}
    >
      <form onSubmit={submit} noValidate>
        {failure && (
          <p role="alert" className="error">
            {failure}
          </p>
        )}
        <fieldset disabled={busy} className="form-grid">
          <label>
            Type
            <select name="type" value={values.type} onChange={change}>
              {TRANSACTION_TYPES.map((t) => (
                <option key={t}>{t}</option>
              ))}
            </select>
          </label>
          {input('transactionDate', 'Date', { type: 'date', required: true })}
          {input('amount', 'Amount (INR)', {
            inputMode: 'decimal',
            placeholder: '0.00',
            required: true,
          })}
          <label>
            Category
            <select name="categoryId" value={values.categoryId} onChange={change}>
              <option value="">Uncategorised</option>
              {available.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
              {values.categoryId && !available.some((c) => c.id === values.categoryId) && (
                <option value={values.categoryId}>
                  {transaction?.categoryName || 'Unavailable category (choose another)'}
                </option>
              )}
            </select>
            {errors.categoryId && <span className="field-error">{errors.categoryId}</span>}
          </label>
          <div className="full">
            {input('description', 'Description', {
              required: true,
              placeholder: 'What was this for?',
            })}
          </div>
          {input('merchant', 'Merchant', { maxLength: 255 })}
          {input('accountLabel', 'Account label', { maxLength: 120 })}
          <label className="full">
            Notes
            <textarea name="notes" value={values.notes} onChange={change} rows={3} />
          </label>
        </fieldset>
        <p className="hint">Amounts are positive. The transaction type records its direction.</p>
        <div className="modal-actions">
          <button type="button" onClick={onClose} disabled={busy}>
            Cancel
          </button>
          <button className="primary" disabled={busy}>
            {busy ? 'Saving…' : 'Save transaction'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
