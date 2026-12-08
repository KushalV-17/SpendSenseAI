import { test, expect } from '@playwright/test';
import path from 'node:path';
test('uploads maps inspects and cancels a preview without touching transactions', async ({
  page,
}) => {
  const session = {
    importId: 'import-1',
    expiresAt: '2099-12-06T12:30:00Z',
    headers: ['Date', 'Narration', 'Withdrawal', 'Deposit', 'Balance', 'Reference'],
    sampleRows: [['01/12/2026', 'Synthetic groceries', '1250.50', '', '48749.50', 'SYN-001']],
    summary: { totalRows: 6 },
  };
  const result = {
    ...session,
    summary: { totalRows: 6, validRows: 3, invalidRows: 2, possibleDuplicates: 1, needsReview: 0 },
    rows: [
      {
        rowNumber: 2,
        date: '2026-12-01',
        description: 'Synthetic groceries',
        amount: 1250.5,
        type: 'EXPENSE',
        balance: 48749.5,
        reference: 'SYN-001',
        status: 'VALID',
        messages: [],
      },
      {
        rowNumber: 3,
        date: null,
        description: 'Bad date',
        amount: 10,
        type: 'EXPENSE',
        status: 'INVALID',
        messages: ['Date does not match dd/MM/yyyy'],
      },
      {
        rowNumber: 4,
        date: '2026-12-01',
        description: 'Synthetic groceries',
        amount: 1250.5,
        type: 'EXPENSE',
        status: 'DUPLICATE_CANDIDATE',
        messages: ['Matches an earlier row'],
      },
      {
        rowNumber: 5,
        date: '2026-12-02',
        description: 'Synthetic salary',
        amount: 50000,
        type: 'INCOME',
        status: 'VALID',
        messages: [],
      },
      {
        rowNumber: 6,
        date: '2026-12-03',
        description: 'Both debit and credit',
        amount: null,
        type: null,
        status: 'INVALID',
        messages: ['Use a positive debit OR credit, not both'],
      },
      {
        rowNumber: 7,
        date: '2026-12-04',
        description: 'Synthetic multiline merchant note',
        amount: 50,
        type: 'EXPENSE',
        status: 'VALID',
        messages: [],
      },
    ],
  };
  let mapped = false,
    cancelled = false,
    ledgerMutations = 0;
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request(),
      url = new URL(req.url());
    if (url.pathname.includes('/imports')) {
      if (url.pathname.endsWith('/mapping')) {
        mapped = true;
        return route.fulfill({ json: result });
      }
      if (req.method() === 'DELETE') {
        cancelled = true;
        return route.fulfill({ status: 204 });
      }
      return route.fulfill({ json: session, status: 201 });
    }
    if (req.method() !== 'GET') ledgerMutations++;
    return route.fulfill({
      json: url.pathname.endsWith('/categories')
        ? []
        : {
            content: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
            first: true,
            last: true,
          },
    });
  });
  await page.goto('/');
  await page.getByRole('button', { name: 'Import statement' }).click();
  await page
    .getByLabel('Statement file')
    .setInputFiles(path.resolve('../backend/src/test/resources/fixtures/synthetic-bank.csv'));
  await page.getByRole('button', { name: 'Upload for preview' }).click();
  for (const [name, value] of [
    ['Date column', 'Date'],
    ['Description column', 'Narration'],
    ['Debit / withdrawal column', 'Withdrawal'],
    ['Credit / deposit column', 'Deposit'],
    ['Balance column (optional)', 'Balance'],
    ['Reference column (optional)', 'Reference'],
  ]) {
    await page.getByRole('dialog').getByRole('combobox', { name, exact: true }).selectOption(value);
  }
  await page.getByLabel('Account label', { exact: true }).fill('Synthetic savings');
  await page.getByRole('button', { name: 'Validate mapping' }).click();
  await expect(page.getByText('6 total', { exact: true })).toBeVisible();
  await expect(page.getByText('Date does not match dd/MM/yyyy')).toBeVisible();
  await page.getByRole('combobox', { name: 'Show rows', exact: true }).selectOption('INVALID');
  await expect(page.getByText('Bad date', { exact: true })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.screenshot({
    path: `test-results/csv-preview-${test.info().project.name}.png`,
    fullPage: true,
  });
  await page.getByRole('button', { name: 'Cancel preview' }).click();
  await expect(page.getByRole('dialog')).not.toBeVisible();
  expect(mapped).toBe(true);
  expect(cancelled).toBe(true);
  expect(ledgerMutations).toBe(0);
});
