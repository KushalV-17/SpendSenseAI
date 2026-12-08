import type { ImportHistoryPage } from '../types';
import type { RequestState } from '../../../shared/types/ledger';
import { useEffect, useState } from 'react';
import { request, errorMessage, isAbortError } from '../../../shared/api/client';
import { Modal } from '../../../shared/ui/Modal';
export default function ImportHistory({
  onClose,
  onResume,
}: {
  onClose: () => void;
  onResume: (id: string) => void;
}) {
  const [page, setPage] = useState(0),
    [retry, setRetry] = useState(0);
  const [state, setState] = useState<RequestState<ImportHistoryPage>>({
    loading: true,
    data: null,
    error: '',
  });
  useEffect(() => {
    const controller = new AbortController();
    let active = true;
    setState({ loading: true, data: null, error: '' });
    request<ImportHistoryPage>(`/imports?page=${page}&size=10`, { signal: controller.signal })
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
  }, [page, retry]);
  return (
    <Modal title="Import history" onClose={onClose} wide>
      {state.loading && <p role="status">Loading import history…</p>}
      {state.error && (
        <div role="alert" className="error">
          {state.error} <button onClick={() => setRetry((n) => n + 1)}>Retry history</button>
        </div>
      )}
      {state.data && (
        <>
          {!state.data.content.length ? (
            <p>No imports yet.</p>
          ) : (
            <div className="table-scroll import-table">
              <table>
                <thead>
                  <tr>
                    <th>File / created</th>
                    <th>Status</th>
                    <th>Rows</th>
                    <th>Import result</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {state.data.content.map((batch) => (
                    <tr key={batch.importId}>
                      <td>
                        {batch.fileName}
                        <span className="merchant">
                          {new Date(batch.createdAt).toLocaleString('en-IN')}
                        </span>
                      </td>
                      <td>{batch.status}</td>
                      <td>{batch.totalRows}</td>
                      <td>
                        {batch.result ? (
                          <>
                            {batch.result.inserted} inserted · {batch.result.skipped} skipped ·{' '}
                            {batch.result.rejected} rejected · {batch.result.reviewRequired} require
                            review
                          </>
                        ) : (
                          'Not confirmed'
                        )}
                      </td>
                      <td>
                        {['UPLOADED', 'PREVIEWED'].includes(batch.status) && (
                          <button onClick={() => onResume(batch.importId)}>Resume preview</button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          <div className="pagination">
            <span>{state.data.totalElements} import batches</span>
            <div>
              <button disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                Previous imports
              </button>
              <button
                disabled={page + 1 >= state.data.totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Next imports
              </button>
            </div>
          </div>
        </>
      )}
      <div className="modal-actions">
        <button onClick={onClose}>Close history</button>
      </div>
    </Modal>
  );
}
