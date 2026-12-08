import type { Mock } from 'vitest';
import { it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import CsvImport from './CsvImport';
import { request as apiRequest, ApiError } from '../../../shared/api/client';
const request: Mock<(path: string, options?: RequestInit) => Promise<unknown>> =
  vi.mocked(apiRequest);
vi.mock(import('../../../shared/api/client'), async (original) => ({
  ...(await original()),
  request: vi.fn(),
}));
beforeEach(() => {
  request.mockReset();
});
const session = {
  importId: 'import-1',
  expiresAt: '2026-12-06T12:30:00Z',
  headers: ['Date', 'Description', 'Amount'],
  sampleRows: [['2026-12-01', 'Coffee', '-25.00']],
  summary: { totalRows: 1 },
};
const result = {
  ...session,
  previewVersion: 1,
  summary: { totalRows: 1, validRows: 0, invalidRows: 0, possibleDuplicates: 0, needsReview: 1 },
  rows: [
    {
      rowNumber: 2,
      date: '2026-12-01',
      description: 'Coffee',
      amount: '25.00',
      type: 'EXPENSE',
      status: 'NEEDS_REVIEW',
      messages: ['Confirm inferred type'],
    },
  ],
};
async function upload() {
  await userEvent.upload(
    screen.getByLabelText('Statement file'),
    new File(['Date,Description,Amount\n2026-12-01,Coffee,-25.00'], 'sample.csv', {
      type: 'text/csv',
    }),
  );
  await userEvent.click(screen.getByRole('button', { name: 'Upload for preview' }));
  await screen.findByText('Map your columns');
}
it('requires a CSV file and leaves the ledger untouched', async () => {
  render(<CsvImport onClose={() => {}} />);
  await userEvent.click(screen.getByRole('button', { name: 'Upload for preview' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Choose a .csv or .xls file.');
  expect(request).not.toHaveBeenCalled();
});
it('uploads, maps, shows review messages and cancels the session', async () => {
  request.mockImplementation((path, opts) =>
    Promise.resolve(
      path.endsWith('/mapping') ? result : opts?.method === 'DELETE' ? null : session,
    ),
  );
  const close = vi.fn();
  render(<CsvImport onClose={close} />);
  await upload();
  await userEvent.type(screen.getByLabelText('Account label'), 'Synthetic savings');
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Date column' }), 'Date');
  await userEvent.selectOptions(
    screen.getByRole('combobox', { name: 'Description column' }),
    'Description',
  );
  await userEvent.selectOptions(
    screen.getByRole('combobox', { name: 'Signed amount column' }),
    'Amount',
  );
  await userEvent.click(screen.getByRole('button', { name: 'Validate mapping' }));
  expect(await screen.findByText('Confirm inferred type')).toBeInTheDocument();
  expect(screen.getByText('₹25.00')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Cancel preview' }));
  await waitFor(() => expect(close).toHaveBeenCalled());
  expect(request.mock.calls.every(([path]) => path.startsWith('/imports'))).toBe(true);
  expect(
    request.mock.calls.find(
      ([path, opts]) => path === '/imports/import-1' && opts?.method === 'DELETE',
    ),
  ).toBeTruthy();
});
it('keeps mapping editable when validation fails and allows retry', async () => {
  request
    .mockResolvedValueOnce(session)
    .mockRejectedValueOnce(new ApiError('Choose debit OR credit'));
  render(<CsvImport onClose={() => {}} />);
  await upload();
  await userEvent.type(screen.getByLabelText('Account label'), 'Synthetic savings');
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Date column' }), 'Date');
  await userEvent.selectOptions(
    screen.getByRole('combobox', { name: 'Description column' }),
    'Description',
  );
  await userEvent.click(screen.getByRole('button', { name: 'Validate mapping' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Choose debit OR credit');
  expect(screen.getByRole('combobox', { name: 'Date column' })).toHaveValue('Date');
});

it('confirms with explicit acknowledgement and reuses the retry key after a failed request', async () => {
  let attempts = 0;
  request.mockImplementation((path) => {
    if (path.endsWith('/confirm')) {
      attempts++;
      return attempts === 1
        ? Promise.reject(new ApiError('Temporary network failure'))
        : Promise.resolve({
            importId: 'import-1',
            status: 'CONFIRMED',
            inserted: 1,
            skipped: 0,
            rejected: 0,
            reviewRequired: 1,
          });
    }
    if (path.endsWith('/mapping')) return Promise.resolve(result);
    if (path === '/imports/import-1') return Promise.resolve({ status: 'PREVIEWED' });
    return Promise.resolve(session);
  });
  const imported = vi.fn();
  render(<CsvImport onClose={() => {}} onImported={imported} />);
  await upload();
  await userEvent.type(screen.getByLabelText('Account label'), 'Synthetic savings');
  await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Date column' }), 'Date');
  await userEvent.selectOptions(
    screen.getByRole('combobox', { name: 'Description column' }),
    'Description',
  );
  await userEvent.selectOptions(
    screen.getByRole('combobox', { name: 'Signed amount column' }),
    'Amount',
  );
  await userEvent.click(screen.getByRole('button', { name: 'Validate mapping' }));
  await screen.findByText('Confirm inferred type');
  expect(screen.getByRole('button', { name: 'Confirm import' })).toBeDisabled();
  await userEvent.click(screen.getByRole('checkbox', { name: /I reviewed the inferred/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Confirm import' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Temporary network failure');
  await userEvent.click(screen.getByRole('button', { name: 'Confirm import' }));
  await screen.findByText('1 inserted');
  const calls = request.mock.calls.filter(([path]) => path.endsWith('/confirm'));
  expect(JSON.parse(String(calls[0]?.[1]?.body))).toEqual(JSON.parse(String(calls[1]?.[1]?.body)));
  expect(imported).toHaveBeenCalledTimes(1);
});
it('recovers a committed result when the confirmation response was lost', async () => {
  request.mockImplementation((path) => {
    if (path.endsWith('/preview'))
      return Promise.resolve({
        ...result,
        status: 'PREVIEWED',
        mapping: {
          dateColumn: 'Date',
          descriptionColumn: 'Description',
          amountColumn: 'Amount',
          accountLabel: 'Synthetic savings',
        },
      });
    if (path.endsWith('/confirm')) return Promise.reject(new ApiError('Connection lost'));
    return Promise.resolve({
      status: 'CONFIRMED',
      result: { inserted: 1, skipped: 0, rejected: 0, reviewRequired: 1 },
    });
  });
  render(<CsvImport importId="import-1" onClose={() => {}} />);
  await screen.findByText('Confirm inferred type');
  await userEvent.click(screen.getByRole('checkbox', { name: /I reviewed the inferred/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Confirm import' }));
  expect(await screen.findByText('1 inserted')).toBeInTheDocument();
});

it('refreshes the preview and exposes duplicate decisions after a confirmation conflict', async () => {
  let previews = 0;
  const conflict = new ApiError('Choose a duplicate decision');
  conflict.status = 409;
  request.mockImplementation((path) => {
    if (path.endsWith('/preview')) {
      previews++;
      return Promise.resolve({
        ...result,
        status: 'PREVIEWED',
        mapping: {
          dateColumn: 'Date',
          descriptionColumn: 'Description',
          amountColumn: 'Amount',
          accountLabel: 'Savings',
        },
        rows:
          previews === 1
            ? result.rows
            : [
                {
                  ...result.rows[0],
                  status: 'DUPLICATE_CANDIDATE',
                  messages: ['New duplicate match'],
                },
              ],
      });
    }
    if (path.endsWith('/confirm')) return Promise.reject(conflict);
    return Promise.resolve({ status: 'PREVIEWED' });
  });
  render(<CsvImport importId="import-1" onClose={() => {}} />);
  await screen.findByText('Confirm inferred type');
  await userEvent.click(screen.getByRole('checkbox', { name: /I reviewed the inferred/ }));
  await userEvent.click(screen.getByRole('button', { name: 'Confirm import' }));
  expect(await screen.findByRole('combobox', { name: 'Decision for row 2' })).toBeInTheDocument();
  expect(screen.getByRole('checkbox', { name: /I reviewed the inferred/ })).not.toBeChecked();
  expect(screen.getByRole('button', { name: 'Confirm import' })).toBeDisabled();
});
it('accepts XLS uploads through the existing preview endpoint', async () => {
  request.mockResolvedValue(session);
  render(<CsvImport onClose={() => {}} />);
  const file = new File([new Uint8Array([0xd0, 0xcf, 0x11, 0xe0])], 'statement.xls', {
    type: 'application/vnd.ms-excel',
  });
  await userEvent.upload(screen.getByLabelText('Statement file'), file);
  await userEvent.click(screen.getByRole('button', { name: 'Upload for preview' }));
  await screen.findByText('Map your columns');
  const body = request.mock.calls[0][1]?.body;
  expect(body).toBeInstanceOf(FormData);
  if (!(body instanceof FormData)) throw new Error('Expected multipart upload');
  expect((body.get('file') as File).name).toBe('statement.xls');
  expect(request.mock.calls[0][0]).toBe('/imports');
});
