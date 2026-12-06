import { useState } from 'react';
import { request, money, dateLabel } from './api';
import { Modal } from './TransactionForm';

const BLANK_MAPPING = {dateColumn:'',descriptionColumn:'',debitColumn:'',creditColumn:'',amountColumn:'',balanceColumn:'',referenceColumn:'',dateFormat:'dd/MM/yyyy'};
export default function CsvImport({onClose}) {
  const [file,setFile] = useState(null);
  const [session,setSession] = useState(null);
  const [mapping,setMapping] = useState(BLANK_MAPPING);
  const [preview,setPreview] = useState(null);
  const [busy,setBusy] = useState(false);
  const [error,setError] = useState('');
  const [status,setStatus] = useState('');
  const [page,setPage] = useState(0);
  async function upload(e) {
    e.preventDefault(); setError('');
    if (!file || !/\.csv$/i.test(file.name)) { setError('Choose a .csv file.'); return; }
    if (file.size > 1024*1024) { setError('CSV files must be at most 1 MiB.'); return; }
    setBusy(true);
    try {
      const form = new FormData(); form.append('file',file);
      setSession(await request('/imports',{method:'POST',body:form}));
    } catch(e) { setError(e.message); }
    finally { setBusy(false); }
  }
  async function map(e) {
    e.preventDefault(); setBusy(true); setError('');
    try {
      const result=await request(`/imports/${session.importId}/mapping`,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(mapping)});
      setPreview(result); setPage(0); setStatus('');
    } catch(e) { setError(e.message); }
    finally { setBusy(false); }
  }
  async function close() {
    if (!session) { onClose(); return; }
    setBusy(true); setError('');
    try { await request(`/imports/${session.importId}`,{method:'DELETE'}); onClose(); }
    catch(e) { if(e.status===404) onClose(); else setError('Could not discard the server preview. Retry cancellation; it will expire automatically after 30 minutes.'); }
    finally { setBusy(false); }
  }
  function change(name,value) {
    setMapping(m=>({...m,[name]:value,...(name==='amountColumn'&&value?{debitColumn:'',creditColumn:''}:{}),...(['debitColumn','creditColumn'].includes(name)&&value?{amountColumn:''}:{})}));
    setPreview(null);
  }
  const select=(name,label,required=false)=><label>{label}<select name={name} value={mapping[name]} required={required} onChange={e=>change(name,e.target.value)}><option value="">{required?'Select a column':'Not mapped'}</option>{session.headers.map(h=><option key={h}>{h}</option>)}</select></label>;
  const rows=preview?.rows.filter(row=>!status||row.status===status)||[];
  return <Modal title="Preview a CSV" onClose={close} busy={busy} wide>
    <p className="import-banner">Preview only — nothing is saved to your ledger. Use a synthetic statement while exploring. Import confirmation arrives in the next phase.</p>
    {error&&<p className="error" role="alert">{error}</p>}
    {!session&&<form onSubmit={upload}><label>CSV statement<input type="file" accept=".csv,text/csv" disabled={busy} onChange={e=>{setFile(e.target.files[0]||null);setError('');}}/></label><p><a className="sample-link" href="/examples/synthetic-bank.csv" download>Download a synthetic sample CSV</a></p><p className="hint">UTF-8 (with optional BOM), comma-separated, header row, up to 1 MiB / 2,000 rows / 50 columns. Quoted commas and multiline fields are supported.</p><div className="modal-actions"><button type="button" disabled={busy} onClick={close}>Cancel</button><button className="primary" disabled={busy}>{busy?'Uploading…':'Upload for preview'}</button></div></form>}
    {session&&<>
      <p className="hint">{session.summary.totalRows} rows detected · Session expires {new Date(session.expiresAt).toLocaleTimeString('en-IN',{hour:'2-digit',minute:'2-digit'})}. Temporary previews are cleared on backend restart.</p>
      <details><summary>View original sample (first 5 rows)</summary><div className="table-scroll import-table"><table><thead><tr>{session.headers.map(h=><th key={h}>{h}</th>)}</tr></thead><tbody>{session.sampleRows.map((r,i)=><tr key={i}>{r.map((c,j)=><td key={j}>{c}</td>)}</tr>)}</tbody></table></div></details>
      <form onSubmit={map}><fieldset className="form-grid mapping-grid" disabled={busy}><legend>Map your columns</legend>
        {select('dateColumn','Date column',true)}{select('descriptionColumn','Description column',true)}
        {select('debitColumn','Debit / withdrawal column')}{select('creditColumn','Credit / deposit column')}
        {select('amountColumn','Signed amount column')}{select('balanceColumn','Balance column (optional)')}{select('referenceColumn','Reference column (optional)')}
        <label>Date format<select value={mapping.dateFormat} onChange={e=>change('dateFormat',e.target.value)}>{['dd/MM/yyyy','dd-MM-yyyy','yyyy-MM-dd','dd/MM/yy','dd-MM-yy'].map(f=><option key={f}>{f}</option>)}</select></label>
      </fieldset><p className="hint">Choose debit/credit columns OR a signed amount column. Signed amounts infer negative = expense, positive = income and require review. Two-digit years mean 2000–2099. INR decimals support Indian/Western comma grouping, currency prefixes and parentheses for negative values.</p><div className="modal-actions"><button type="button" disabled={busy} onClick={close}>Cancel preview</button><button className="primary" disabled={busy}>{busy?'Validating…':'Validate mapping'}</button></div></form>
      {preview&&<section aria-label="CSV preview results"><div className="import-summary" role="status"><strong>{preview.summary.totalRows} total</strong><span>{preview.summary.validRows} valid</span><span>{preview.summary.invalidRows} invalid</span><span>{preview.summary.possibleDuplicates} duplicate candidates</span><span>{preview.summary.needsReview} need review</span></div>
        <p className="hint">Duplicate candidates match an earlier row in this file only. Existing ledger duplicate checks and import confirmation are Phase 6. A valid preview row has passed parsing, not categorisation.</p>
        <label className="preview-filter">Show rows<select value={status} onChange={e=>{setStatus(e.target.value);setPage(0);}}><option value="">All rows</option>{['VALID','INVALID','DUPLICATE_CANDIDATE','NEEDS_REVIEW'].map(s=><option key={s}>{s}</option>)}</select></label>
        <div className="table-scroll import-table"><table><thead><tr><th>CSV row</th><th>Date</th><th>Description</th><th>Amount (INR)</th><th>Type</th><th>Balance (INR)</th><th>Reference</th><th>Status / messages</th></tr></thead><tbody>{rows.slice(page*50,(page+1)*50).map(r=><tr key={r.rowNumber}><td>{r.rowNumber}</td><td>{r.date?dateLabel(r.date):'—'}</td><td>{r.description||'—'}</td><td>{r.amount!=null?money(r.amount):'—'}</td><td>{r.type||'—'}</td><td>{r.balance!=null?money(r.balance):'—'}</td><td>{r.reference||'—'}</td><td><strong>{r.status}</strong>{r.messages.map((m,i)=><p key={i}>{m}</p>)}</td></tr>)}</tbody></table></div>
        {!rows.length&&<p>No rows match this status.</p>}
        <div className="pagination"><span>{rows.length?`${page*50+1}–${Math.min(rows.length,(page+1)*50)} of ${rows.length}`:'0 rows'}</span><div><button disabled={page===0} onClick={()=>setPage(p=>p-1)}>Previous rows</button><button disabled={(page+1)*50>=rows.length} onClick={()=>setPage(p=>p+1)}>Next rows</button></div></div>
      </section>}
    </>}
  </Modal>;
}
