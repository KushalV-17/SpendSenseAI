import { test, expect } from '@playwright/test';
import path from 'node:path';
test('confirms reviewed rows and displays durable import history', async ({ page }) => {
  const session = {
    importId: 'batch-1',
    status: 'UPLOADED',
    expiresAt: '2099-12-06T12:30:00Z',
    previewVersion: 0,
    headers: ['Date', 'Description', 'Amount'],
    sampleRows: [['2026-12-01', 'Synthetic groceries', '-50']],
    summary: { totalRows: 3 },
  };
  const preview = {
    ...session,
    status: 'PREVIEWED',
    previewVersion: 2,
    summary: { totalRows: 3, validRows: 0, invalidRows: 1, possibleDuplicates: 1, needsReview: 1 },
    rows: [
      {
        rowNumber: 2,
        date: '2026-12-01',
        description: 'Synthetic groceries',
        amount: '50.00',
        type: 'EXPENSE',
        status: 'NEEDS_REVIEW',
        messages: ['Type requires review'],
      },
      {
        rowNumber: 3,
        date: '2026-12-01',
        description: 'Possible duplicate',
        amount: '50.00',
        type: 'EXPENSE',
        status: 'DUPLICATE_CANDIDATE',
        messages: ['Choose a decision'],
      },
      {
        rowNumber: 4,
        date: null,
        description: 'Invalid date',
        amount: null,
        type: null,
        status: 'INVALID',
        messages: ['Date is invalid'],
      },
    ],
  };
  const result = {
    importId: 'batch-1',
    status: 'CONFIRMED',
    inserted: 1,
    skipped: 1,
    rejected: 1,
    reviewRequired: 1,
  };
  let confirmed = false,
    confirmationCount = 0;
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request(),
      url = new URL(req.url());
    if (url.pathname.endsWith('/categories')) return route.fulfill({ json: [] });
    if (url.pathname.includes('/transactions'))
      return route.fulfill({
        json: {
          content: confirmed
            ? [
                {
                  id: 't1',
                  transactionDate: '2026-12-01',
                  description: 'Synthetic groceries',
                  amount: '50.00',
                  currency: 'INR',
                  type: 'EXPENSE',
                  needsReview: true,
                },
              ]
            : [],
          page: 0,
          size: 20,
          totalElements: confirmed ? 1 : 0,
          totalPages: confirmed ? 1 : 0,
          first: true,
          last: true,
        },
      });
    if (url.pathname.endsWith('/confirm')) {
      const body = req.postDataJSON();
      expect(body.previewVersion).toBe(2);
      expect(body.acknowledgeReview).toBe(true);
      expect(body.acceptRejectedRows).toBe(true);
      expect(body.decisions).toEqual({ '3': 'SKIP' });
      expect(body.idempotencyKey).toBeTruthy();
      confirmationCount++;
      confirmed = true;
      return route.fulfill({ json: result });
    }
    if (url.pathname.endsWith('/mapping')) return route.fulfill({ json: preview });
    if (req.method() === 'GET' && url.pathname === '/api/v1/imports')
      return route.fulfill({
        json: {
          content: [
            {
              importId: 'batch-1',
              fileName: 'synthetic-bank.csv',
              status: 'CONFIRMED',
              totalRows: 3,
              createdAt: '2026-12-01T00:00:00Z',
              result,
            },
          ],
          totalElements: 1,
          totalPages: 1,
        },
      });
    return route.fulfill({ status: 201, json: session });
  });
  await page.goto('/');
  await page.getByRole('button', { name: 'Import statement', exact: true }).click();
  await page
    .getByLabel('Statement file')
    .setInputFiles(path.resolve('../backend/src/test/resources/fixtures/synthetic-bank.csv'));
  await page.getByRole('button', { name: 'Upload for preview' }).click();
  await page.getByLabel('Account label', { exact: true }).fill('Synthetic savings');
  for (const [name, value] of [
    ['Date column', 'Date'],
    ['Description column', 'Description'],
    ['Signed amount column', 'Amount'],
  ])
    await page.getByRole('combobox', { name, exact: true }).selectOption(value);
  await page.getByRole('button', { name: 'Validate mapping' }).click();
  await expect(page.getByRole('button', { name: 'Confirm import' })).toBeDisabled();
  await page
    .getByRole('combobox', { name: 'Decision for row 3', exact: true })
    .selectOption('SKIP');
  await page.getByRole('checkbox', { name: /I reviewed the inferred/ }).check();
  await page.getByRole('checkbox', { name: /Reject the 1 invalid/ }).check();
  await page.getByRole('button', { name: 'Confirm import', exact: true }).click();
  await expect(page.getByText('1 inserted', { exact: true })).toBeVisible();
  await expect(page.getByText('1 skipped', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Done', exact: true }).click();
  await expect(page.getByText('Synthetic groceries', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Import history', exact: true }).click();
  await expect(page.getByRole('cell', { name: /^synthetic-bank\.csv/ })).toBeVisible();
  await expect(
    page.getByText('1 inserted · 1 skipped · 1 rejected · 1 require review'),
  ).toBeVisible();
  expect(confirmationCount).toBe(1);
  await page.screenshot({
    path: `test-results/import-history-${test.info().project.name}.png`,
    fullPage: true,
  });
  await page.getByRole('button', { name: 'Close history' }).click();
});
