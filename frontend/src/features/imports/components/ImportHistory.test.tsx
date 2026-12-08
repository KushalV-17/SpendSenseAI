import type { Mock } from 'vitest';
import { it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import ImportHistory from './ImportHistory';
import { request as apiRequest } from '../../../shared/api/client';
const request: Mock<(path: string, options?: RequestInit) => Promise<unknown>> =
  vi.mocked(apiRequest);
vi.mock(import('../../../shared/api/client'), async (original) => ({
  ...(await original()),
  request: vi.fn(),
}));
it('shows persisted results and resumes unconfirmed drafts', async () => {
  request.mockResolvedValue({
    content: [
      {
        importId: 'done',
        fileName: 'first.csv',
        status: 'CONFIRMED',
        totalRows: 2,
        createdAt: '2026-12-01T00:00:00Z',
        result: { inserted: 1, skipped: 1, rejected: 0, reviewRequired: 1 },
      },
      {
        importId: 'draft',
        fileName: 'second.csv',
        status: 'PREVIEWED',
        totalRows: 1,
        createdAt: '2026-12-02T00:00:00Z',
      },
    ],
    totalElements: 2,
    totalPages: 1,
  });
  const resume = vi.fn();
  render(<ImportHistory onClose={() => {}} onResume={resume} />);
  expect(await screen.findByText(/1 inserted · 1 skipped/)).toBeInTheDocument();
  await userEvent.click(screen.getByRole('button', { name: 'Resume preview' }));
  expect(resume).toHaveBeenCalledWith('draft');
});
