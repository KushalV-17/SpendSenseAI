import type { Mock } from 'vitest';
import { it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import DataManagement from './DataManagement';
import { request as apiRequest } from '../../../shared/api/client';
const request: Mock<(path: string, options?: RequestInit) => Promise<unknown>> =
  vi.mocked(apiRequest);
vi.mock(import('../../../shared/api/client'), async (original) => ({
  ...(await original()),
  request: vi.fn(),
}));
beforeEach(() => request.mockReset());
it('keeps reset unavailable when server opt-in is disabled', async () => {
  request.mockResolvedValue({
    resetEnabled: false,
    transactions: 2,
    imports: 1,
    rules: 0,
    customCategories: 0,
  });
  render(<DataManagement onClose={() => {}} onReset={() => {}} />);
  expect(await screen.findByText(/Reset is disabled/)).toBeInTheDocument();
  expect(
    screen.queryByRole('button', { name: 'Permanently reset my workspace' }),
  ).not.toBeInTheDocument();
});
it('requires backup and exact phrase before a destructive reset request', async () => {
  request.mockResolvedValue({
    resetEnabled: true,
    transactions: 2,
    imports: 1,
    rules: 0,
    customCategories: 0,
  });
  const reset = vi.fn();
  render(<DataManagement onClose={() => {}} onReset={reset} />);
  const button = await screen.findByRole('button', { name: 'Permanently reset my workspace' });
  expect(button).toBeDisabled();
  await userEvent.type(screen.getByLabelText('Type DELETE MY LOCAL DATA'), 'DELETE MY LOCAL DATA');
  expect(button).toBeDisabled();
  await userEvent.click(screen.getByRole('checkbox'));
  expect(button).toBeEnabled();
  await userEvent.click(button);
  expect(request.mock.calls[1][0]).toBe('/data/reset');
  expect(JSON.parse(String(request.mock.calls[1][1]?.body))).toEqual({
    backupConfirmed: true,
    confirmation: 'DELETE MY LOCAL DATA',
  });
  expect(reset).toHaveBeenCalled();
});
it('retains reset confirmation and shows a server failure', async () => {
  request
    .mockResolvedValueOnce({ resetEnabled: true })
    .mockRejectedValueOnce(new Error('Reset failed safely'));
  render(<DataManagement onClose={() => {}} onReset={() => {}} />);
  await screen.findByRole('checkbox');
  await userEvent.click(screen.getByRole('checkbox'));
  await userEvent.type(screen.getByLabelText('Type DELETE MY LOCAL DATA'), 'DELETE MY LOCAL DATA');
  await userEvent.click(screen.getByRole('button', { name: 'Permanently reset my workspace' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Reset failed safely');
  expect(screen.getByLabelText('Type DELETE MY LOCAL DATA')).toHaveValue('DELETE MY LOCAL DATA');
});
