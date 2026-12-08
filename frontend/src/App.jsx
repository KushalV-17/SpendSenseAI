import { useEffect, useState } from 'react';
import { request, transactionBody, money, dateLabel } from './api';
import DataManagement from './DataManagement';
import Dashboard from './Dashboard';
import CsvImport from './CsvImport';
import CategoryReview from './CategoryReview';
import MerchantRules from './MerchantRules';
import ImportHistory from './ImportHistory';
import TransactionForm, { Modal, TYPES } from './TransactionForm';

const EMPTY_FILTERS = { currency:'', merchant:'', merchantExact:'', merchantMissing:'', search:'', from:'', to:'', type:'', categoryId:'', needsReview:'', sort:'transactionDate,desc', uncategorised:'' };
export default function App() {
  const [showData,setShowData]=useState(false);
  const [view,setView]=useState(location.hash==='#dashboard'?'dashboard':'ledger');
  useEffect(()=>{const update=()=>setView(location.hash==='#dashboard'?'dashboard':'ledger');window.addEventListener('hashchange',update);return()=>window.removeEventListener('hashchange',update);},[]);
  function drill(filters){const next={...EMPTY_FILTERS,...filters};setFilters(next);setDraft(next);setPage(0);setView('ledger');location.hash='ledger';}
  const [reviewing,setReviewing]=useState(null);
  const [showRules,setShowRules]=useState(false);
  const [showImport,setShowImport] = useState(false);
  const [resumeImport,setResumeImport] = useState(null);
  const [showHistory,setShowHistory] = useState(false);
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [draft, setDraft] = useState(EMPTY_FILTERS);
  const [filterError, setFilterError] = useState('');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [revision, setRevision] = useState(0);
  const [listing, setListing] = useState({ loading:true, data:null, error:'' });
  const [categoryState, setCategoryState] = useState({ loading:true, data:[], error:'' });
  const [categoryRetry, setCategoryRetry] = useState(0);
  const [editor, setEditor] = useState(null);
  const [deleting, setDeleting] = useState(null);
  const [deletingBusy, setDeletingBusy] = useState(false);
  const [deleteError, setDeleteError] = useState('');
  const [notice, setNotice] = useState('');

  useEffect(() => {
    const controller = new AbortController(); let active = true;
    setCategoryState({ loading:true, data:[], error:'' });
    request('/categories', { signal:controller.signal }).then(data => { if (active) setCategoryState({ loading:false, data, error:'' }); })
      .catch(error => { if (active && error.name !== 'AbortError') setCategoryState({ loading:false, data:[], error:error.message }); });
    return () => { active = false; controller.abort(); };
  }, [categoryRetry]);
  useEffect(() => {
    if(view!=='ledger')return;
    const controller = new AbortController(); let active = true;
    setListing({ loading:true, data:null, error:'' });
    const query = new URLSearchParams({ page:String(page), size:String(size) });
    Object.entries(filters).forEach(([key,value]) => { if (value) query.set(key,value); });
    request(`/transactions?${query}`, { signal:controller.signal }).then(data => {
      if (!active) return;
      if (page > 0 && page >= data.totalPages) { setPage(Math.max(0, data.totalPages - 1)); return; }
      setListing({ loading:false, data, error:'' });
    }).catch(error => { if (active && error.name !== 'AbortError') setListing({ loading:false, data:null, error:error.message }); });
    return () => { active = false; controller.abort(); };
  }, [filters,page,size,revision,view]);

  function applyFilters(e) {
    e.preventDefault();
    if (draft.from && draft.to && draft.from > draft.to) { setFilterError('Start date must be on or before end date.'); return; }
    setFilterError(''); setFilters({...draft}); setPage(0);
  }
  function reviewFilter(unresolved){
    const next={...filters,needsReview:unresolved?'':'true',uncategorised:unresolved?'true':'',categoryId:unresolved?'':filters.categoryId};
    setDraft(next);setFilters(next);setPage(0);setFilterError('');
  }
  function resetFilters() { setDraft(EMPTY_FILTERS); setFilters(EMPTY_FILTERS); setFilterError(''); setPage(0); }
  async function save(values) {
    const editing = editor.transaction;
    await request(`/transactions${editing ? '/' + editing.id : ''}`, { method:editing ? 'PUT' : 'POST', headers:{ 'Content-Type':'application/json' }, body:transactionBody(values) });
    setEditor(null); setNotice(editing ? 'Transaction updated.' : 'Transaction added.'); setRevision(n => n + 1);
  }
  async function remove() {
    setDeletingBusy(true); setDeleteError('');
    try {
      await request(`/transactions/${deleting.id}`, { method:'DELETE' });
      setDeleting(null); setNotice('Transaction deleted.'); setRevision(n => n + 1);
    } catch (error) { setDeleteError(error.message); }
    finally { setDeletingBusy(false); }
  }
  const data = listing.data;
  const field = (name,label,type = 'text') => <label>{label}<input type={type} value={draft[name]} onChange={e => setDraft({...draft,[name]:e.target.value})}/></label>;
  const select = (name,label,options) => <label>{label}<select value={draft[name]} onChange={e => setDraft({...draft,[name]:e.target.value})}>{options.map(([value,text]) => <option key={value} value={value}>{text}</option>)}</select></label>;
  return <div className="app-shell">
    <aside className="sidebar"><a className="brand" href="#ledger"><span className="brand-mark">S</span>SpendSense<span className="brand-dot">●</span></a><p className="nav-label">YOUR WORKSPACE</p><nav><a href="#dashboard" aria-current={view==='dashboard'?'page':undefined} onClick={()=>setView('dashboard')}>◫ Dashboard</a><a href="#ledger" aria-current={view==='ledger'?'page':undefined} onClick={()=>setView('ledger')}><span>▤</span> Transactions</a></nav><button className="text-button" onClick={()=>setShowData(true)}>Your data</button><div className="sidebar-note"><span className="live-dot"/> Local workspace<p>Your everyday money,<br/>a little more clear.</p></div></aside>
    <div className="workspace"><header className="topbar"><span>Personal finance <span className="slash">/</span> <strong>{view==='dashboard'?'Dashboard':'Ledger'}</strong></span><span className="profile">K<span>Local account</span></span></header>
    <main id="ledger">{view==='dashboard'&&<Dashboard revision={revision} onDrill={drill} onAdd={()=>setEditor({transaction:null})} onImport={()=>{setResumeImport(null);setShowImport(true);}}/>}<div hidden={view!=='ledger'}><div className="page-heading"><div><p className="eyebrow">A LITTLE CLARITY, EVERY DAY</p><h1>Your transactions</h1><p className="subtitle">Keep track of what comes in, goes out, and moves around.</p></div><div className="heading-actions"><button onClick={()=>setShowRules(true)}>Merchant rules</button><button onClick={()=>setShowHistory(true)}>Import history</button><button onClick={()=>{setResumeImport(null);setShowImport(true);}}>Preview CSV</button><button className="primary add" disabled={categoryState.loading || !!categoryState.error} onClick={() => { setNotice(''); setEditor({transaction:null}); }}><span aria-hidden="true">＋</span> Add transaction</button></div></div>
      <div className="ledger-summary"><div><span className="summary-icon">▤</span><div><span className="muted">Matching transactions</span><strong>{data ? data.totalElements.toLocaleString('en-IN') : '—'}</strong></div></div><p>{filters.currency?`Amounts in ${filters.currency}`:'Amounts carry their recorded currency'} · Dates shown as recorded</p><span className="pill">MANUAL LEDGER</span></div>
      <p role="status" className="notice">{notice}</p>
      {categoryState.error && <div className="error" role="alert">Categories could not be loaded: {categoryState.error} <button onClick={() => setCategoryRetry(n=>n+1)}>Retry categories</button></div>}
      <section className="ledger-card" aria-label="Transaction ledger">
        <form className="filters" onSubmit={applyFilters}>
          <div className="filter-heading"><h2>Transaction history</h2><div className="review-tools"><button type="button" onClick={()=>reviewFilter(false)}>Needs review only</button><button type="button" onClick={()=>reviewFilter(true)}>Uncategorised only</button></div></div>
          <div className="filter-grid">{field('search','Search description or merchant')}{field('currency','Currency')}{field('merchant','Merchant filter')}{select('merchantExact','Merchant matching',[['','Contains'],['true','Exact']])}{field('from','From','date')}{field('to','To','date')}
            {select('type','Type',[['','All types'],...TYPES.map(t=>[t,t])])}
            {select('uncategorised','Category state',[['','All category states'],['true','Uncategorised'],['false','Categorised']])}
            {select('categoryId','Category',[['','All categories'],...categoryState.data.map(c=>[c.id,c.name])])}
            {select('needsReview','Review status',[['','All transactions'],['true','Needs review'],['false','Reviewed']])}
            {select('sort','Sort by',[['transactionDate,desc','Newest first'],['transactionDate,asc','Oldest first'],['amount,desc','Amount: high to low'],['amount,asc','Amount: low to high'],['createdAt,desc','Recently added']])}
            <div className="filter-buttons"><button type="submit">Apply filters</button><button type="button" className="text-button" onClick={resetFilters}>Reset</button></div>
          </div>{filterError && <p role="alert" className="field-error">{filterError}</p>}
        </form>
        {listing.loading && <div className="state" role="status"><span className="spinner"/>Loading your transactions…</div>}
        {listing.error && <div className="state error" role="alert"><h3>We couldn’t load your ledger</h3><p>{listing.error}</p><button onClick={() => setRevision(n=>n+1)}>Try again</button></div>}
        {data && data.content.length === 0 && <div className="state"><div className="empty-icon">▤</div><h3>No transactions found</h3><p>Add your first transaction or adjust the filters to see more.</p><button onClick={resetFilters}>Clear filters</button></div>}
        {data && data.content.length > 0 && <div className="table-scroll"><table><caption className="sr-only">Transactions matching the applied filters</caption><thead><tr><th>Date</th><th>Description</th><th>Category</th><th>Type</th><th className="amount">Amount</th><th><span className="sr-only">Actions</span></th></tr></thead><tbody>{data.content.map(t => <tr key={t.id}>
          <td className="date">{dateLabel(t.transactionDate)}</td><td><strong className="description">{t.description}</strong><span className="merchant">{t.merchant || t.accountLabel || 'Manual entry'}</span></td><td>{t.categoryName || <span className="muted">Uncategorised</span>}{t.needsReview && <span className="review">Needs review</span>}<span className="provenance">{(t.categorisationSource||'UNRESOLVED').replaceAll('_',' ')}{t.categorisationConfidence!=null?` · ${Math.round(Number(t.categorisationConfidence)*100)}%`:''}{t.manualLocked?' · Protected':''}</span></td><td><span className={`type type-${t.type.toLowerCase()}`}>{t.type}</span></td><td className="amount money">{money(t.amount,t.currency)}</td><td><div className="row-actions"><button className="text-button" disabled={categoryState.loading||!!categoryState.error} aria-label={`Review ${t.description}`} onClick={()=>setReviewing(t)}>Review</button><button className="text-button" disabled={categoryState.loading || !!categoryState.error} aria-label={`Edit ${t.description}`} onClick={() => {setNotice(''); setEditor({transaction:t});}}>Edit</button><button className="text-button danger-text" aria-label={`Delete ${t.description}`} onClick={() => {setDeleteError(''); setDeleting(t);}}>Delete</button></div></td>
        </tr>)}</tbody></table></div>}
        <footer className="pagination"><label>Rows per page <select value={size} onChange={e => {setSize(Number(e.target.value));setPage(0);}}>{[10,20,50,100].map(n=><option key={n}>{n}</option>)}</select></label><span>{data ? `${data.totalElements ? page*size+1 : 0}–${Math.min((page+1)*size,data.totalElements)} of ${data.totalElements}` : '—'}</span><div><button aria-label="Previous page" disabled={!data || page===0} onClick={()=>setPage(p=>p-1)}>←</button><button aria-label="Next page" disabled={!data || data.last} onClick={()=>setPage(p=>p+1)}>→</button></div></footer>
      </section><p className="footnote">A clearer ledger starts with one transaction. Transfers and refunds keep their own types.</p></div>
    </main></div>
    {showData&&<DataManagement onClose={()=>setShowData(false)} onReset={()=>{setShowData(false);resetFilters();setRevision(n=>n+1);setCategoryRetry(n=>n+1);setNotice('Workspace reset. Import receipts and saved rules were removed.');}}/>}
    {showRules&&<MerchantRules onClose={()=>setShowRules(false)}/>}
    {reviewing&&<CategoryReview transaction={reviewing} categories={categoryState.data} onClose={()=>setReviewing(null)} onUpdated={message=>{setReviewing(null);setNotice(message);setRevision(n=>n+1);}}/>}
    {showHistory && <ImportHistory onClose={()=>setShowHistory(false)} onResume={id=>{setResumeImport(id);setShowHistory(false);setShowImport(true);}}/>}
    {showImport && <CsvImport importId={resumeImport} onClose={()=>setShowImport(false)} onImported={()=>{setRevision(n=>n+1);setNotice('CSV import confirmed. Check import history for the saved result.');}}/>}
    {editor && <TransactionForm transaction={editor.transaction} categories={categoryState.data} onSave={save} onClose={()=>setEditor(null)}/>}
    {deleting && <Modal title="Delete transaction?" onClose={()=>setDeleting(null)} busy={deletingBusy}><p>Delete “{deleting.description}” for {money(deleting.amount,deleting.currency)}? This permanently removes the transaction and cannot be undone.</p>{deleteError && <p className="error" role="alert">{deleteError}</p>}<div className="modal-actions"><button disabled={deletingBusy} onClick={()=>setDeleting(null)}>Cancel</button><button className="danger" disabled={deletingBusy} onClick={remove}>{deletingBusy ? 'Deleting…' : 'Delete transaction'}</button></div></Modal>}
  </div>;
}
