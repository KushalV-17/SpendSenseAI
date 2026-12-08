import TransactionLedger from '../features/transactions/components/TransactionLedger';
import { EMPTY_FILTERS } from '../features/transactions/lib/filters';
import { listCategories, saveTransaction, deleteTransaction } from '../features/transactions/api';
import type {
  Category,
  Transaction,
  TransactionValues,
  DrillFilters,
} from '../shared/types/ledger';
import { useEffect, useState } from 'react';
import { errorMessage, isAbortError } from '../shared/api/client';
import { money } from '../shared/lib/money';
import DataManagement from '../features/data/components/DataManagement';
import Dashboard from '../features/reports/components/Dashboard';
import CsvImport from '../features/imports/components/CsvImport';
import CategoryReview from '../features/transactions/components/CategoryReview';
import MerchantRules from '../features/transactions/components/MerchantRules';
import ImportHistory from '../features/imports/components/ImportHistory';
import { Modal } from '../shared/ui/Modal';
import TransactionForm from '../features/transactions/components/TransactionForm';

export default function App() {
  const [showData, setShowData] = useState(false);
  const [view, setView] = useState<'dashboard' | 'ledger'>(
    location.hash === '#dashboard' ? 'dashboard' : 'ledger',
  );
  useEffect(() => {
    const update = () => setView(location.hash === '#dashboard' ? 'dashboard' : 'ledger');
    window.addEventListener('hashchange', update);
    return () => window.removeEventListener('hashchange', update);
  }, []);
  function drill(filters: DrillFilters) {
    const next = { ...EMPTY_FILTERS, ...filters };
    setFilters(next);
    setView('ledger');
    location.hash = 'ledger';
  }
  const [reviewing, setReviewing] = useState<Transaction | null>(null);
  const [showRules, setShowRules] = useState(false);
  const [showImport, setShowImport] = useState(false);
  const [resumeImport, setResumeImport] = useState<string | null>(null);
  const [showHistory, setShowHistory] = useState(false);
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [revision, setRevision] = useState(0);
  const [categoryState, setCategoryState] = useState<{
    loading: boolean;
    data: Category[];
    error: string;
  }>({ loading: true, data: [], error: '' });
  const [categoryRetry, setCategoryRetry] = useState(0);
  const [editor, setEditor] = useState<{ transaction: Transaction | null } | null>(null);
  const [deleting, setDeleting] = useState<Transaction | null>(null);
  const [deletingBusy, setDeletingBusy] = useState(false);
  const [deleteError, setDeleteError] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setCategoryState({ loading: true, data: [], error: '' });
    listCategories(controller.signal)
      .then((data) => {
        if (active) setCategoryState({ loading: false, data, error: '' });
      })
      .catch((error) => {
        if (active && !isAbortError(error))
          setCategoryState({ loading: false, data: [], error: errorMessage(error) });
      });
    return () => {
      active = false;
      controller.abort();
    };
  }, [categoryRetry]);
  function resetFilters() {
    setFilters({ ...EMPTY_FILTERS });
  }
  async function save(values: TransactionValues) {
    if (!editor) return;
    const editing = editor.transaction;
    await saveTransaction(values, editing?.id);
    setEditor(null);
    setNotice(editing ? 'Transaction updated.' : 'Transaction added.');
    setRevision((n) => n + 1);
  }
  async function remove() {
    if (!deleting) return;
    setDeletingBusy(true);
    setDeleteError('');
    try {
      await deleteTransaction(deleting.id);
      setDeleting(null);
      setNotice('Transaction deleted.');
      setRevision((n) => n + 1);
    } catch (error) {
      setDeleteError(errorMessage(error));
    } finally {
      setDeletingBusy(false);
    }
  }
  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#ledger">
          <span className="brand-mark">S</span>SpendSense<span className="brand-dot">●</span>
        </a>
        <p className="nav-label">YOUR WORKSPACE</p>
        <nav>
          <a
            href="#dashboard"
            aria-current={view === 'dashboard' ? 'page' : undefined}
            onClick={() => setView('dashboard')}
          >
            ◫ Dashboard
          </a>
          <a
            href="#ledger"
            aria-current={view === 'ledger' ? 'page' : undefined}
            onClick={() => setView('ledger')}
          >
            <span>▤</span> Transactions
          </a>
        </nav>
        <button className="text-button" onClick={() => setShowData(true)}>
          Your data
        </button>
        <div className="sidebar-note">
          <span className="live-dot" /> Local workspace
          <p>
            Your everyday money,
            <br />a little more clear.
          </p>
        </div>
      </aside>
      <div className="workspace">
        <header className="topbar">
          <span>
            Personal finance <span className="slash">/</span>{' '}
            <strong>{view === 'dashboard' ? 'Dashboard' : 'Ledger'}</strong>
          </span>
          <span className="profile">
            K<span>Local account</span>
          </span>
        </header>
        <main id="ledger">
          {view === 'dashboard' && (
            <Dashboard
              revision={revision}
              onDrill={drill}
              onAdd={() => setEditor({ transaction: null })}
              onImport={() => {
                setResumeImport(null);
                setShowImport(true);
              }}
            />
          )}
          <TransactionLedger
            active={view === 'ledger'}
            filters={filters}
            onFiltersChange={setFilters}
            revision={revision}
            categories={categoryState.data}
            categoriesLoading={categoryState.loading}
            categoriesError={categoryState.error}
            onRetryCategories={() => setCategoryRetry((n) => n + 1)}
            notice={notice}
            onAdd={() => {
              setNotice('');
              setEditor({ transaction: null });
            }}
            onEdit={(transaction) => {
              setNotice('');
              setEditor({ transaction });
            }}
            onDelete={(transaction) => {
              setDeleteError('');
              setDeleting(transaction);
            }}
            onReview={setReviewing}
            onRules={() => setShowRules(true)}
            onHistory={() => setShowHistory(true)}
            onImport={() => {
              setResumeImport(null);
              setShowImport(true);
            }}
          />
        </main>
      </div>
      {showData && (
        <DataManagement
          onClose={() => setShowData(false)}
          onReset={() => {
            setShowData(false);
            resetFilters();
            setRevision((n) => n + 1);
            setCategoryRetry((n) => n + 1);
            setNotice('Workspace reset. Import receipts and saved rules were removed.');
          }}
        />
      )}
      {showRules && <MerchantRules onClose={() => setShowRules(false)} />}
      {reviewing && (
        <CategoryReview
          transaction={reviewing}
          categories={categoryState.data}
          onClose={() => setReviewing(null)}
          onUpdated={(message) => {
            setReviewing(null);
            setNotice(message);
            setRevision((n) => n + 1);
          }}
        />
      )}
      {showHistory && (
        <ImportHistory
          onClose={() => setShowHistory(false)}
          onResume={(id) => {
            setResumeImport(id);
            setShowHistory(false);
            setShowImport(true);
          }}
        />
      )}
      {showImport && (
        <CsvImport
          importId={resumeImport}
          onClose={() => setShowImport(false)}
          onImported={() => {
            setRevision((n) => n + 1);
            setNotice('CSV import confirmed. Check import history for the saved result.');
          }}
        />
      )}
      {editor && (
        <TransactionForm
          transaction={editor.transaction}
          categories={categoryState.data}
          onSave={save}
          onClose={() => setEditor(null)}
        />
      )}
      {deleting && (
        <Modal title="Delete transaction?" onClose={() => setDeleting(null)} busy={deletingBusy}>
          <p>
            Delete “{deleting.description}” for {money(deleting.amount, deleting.currency)}? This
            permanently removes the transaction and cannot be undone.
          </p>
          {deleteError && (
            <p className="error" role="alert">
              {deleteError}
            </p>
          )}
          <div className="modal-actions">
            <button disabled={deletingBusy} onClick={() => setDeleting(null)}>
              Cancel
            </button>
            <button className="danger" disabled={deletingBusy} onClick={remove}>
              {deletingBusy ? 'Deleting…' : 'Delete transaction'}
            </button>
          </div>
        </Modal>
      )}
    </div>
  );
}
