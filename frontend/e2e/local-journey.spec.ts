import path from 'node:path';
import type { LedgerExport } from '../src/features/data/types';
import { test, expect } from '@playwright/test';
import fs from 'node:fs/promises';
test.describe.configure({ mode: 'serial' });
test.skip(
  !process.env.PLAYWRIGHT_REAL_BACKEND,
  'Run through LocalBrowserJourneyTest with an isolated backend.',
);
test('real backend: manual entry, CSV confirmation, review, reports, export and reset', async ({
  page,
}) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'Add transaction', exact: true }).click();
  await page.getByRole('dialog').getByLabel('Date', { exact: true }).fill('2026-11-01');
  await page.getByLabel('Amount (INR)').fill('1000.00');
  await page.getByLabel('Description', { exact: true }).fill('Synthetic income');
  await page
    .getByRole('dialog')
    .getByRole('combobox', { name: 'Type', exact: true })
    .selectOption('INCOME');
  await page.getByRole('button', { name: 'Save transaction' }).click();
  await expect(page.getByText('Synthetic income', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Import statement', exact: true }).click();
  await page.getByLabel('Statement file').setInputFiles({
    name: 'synthetic.csv',
    mimeType: 'text/csv',
    buffer: Buffer.from('Date,Description,Amount\n2026-11-02,Synthetic cafe,-125.25\n'),
  });
  await page.getByRole('button', { name: 'Upload for preview' }).click();
  await page.getByLabel('Account label', { exact: true }).fill('Synthetic account');
  for (const [name, value] of [
    ['Date column', 'Date'],
    ['Description column', 'Description'],
    ['Signed amount column', 'Amount'],
  ])
    await page.getByRole('combobox', { name, exact: true }).selectOption(value);
  await page.getByRole('combobox', { name: 'Date format', exact: true }).selectOption('yyyy-MM-dd');
  await page.getByRole('button', { name: 'Validate mapping' }).click();
  await page.getByRole('checkbox', { name: /I reviewed the inferred/ }).check();
  await page.getByRole('button', { name: 'Confirm import', exact: true }).click();
  await expect(page.getByText('1 inserted', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Done', exact: true }).click();
  await page.getByRole('button', { name: 'Review Synthetic cafe', exact: true }).click();
  await page.getByRole('button', { name: 'Request optional suggestion' }).click();
  await expect(page.getByRole('dialog').getByRole('status')).toContainText('disabled');
  await page
    .getByRole('combobox', { name: 'Correct category' })
    .selectOption({ label: 'Food & Dining' });
  await page.getByRole('button', { name: 'Save correction' }).click();
  await page.getByRole('link', { name: /Dashboard/ }).click();
  await page.getByLabel('Report from').fill('2026-11-01');
  await page.getByLabel('Report to').fill('2026-11-30');
  await page.getByRole('button', { name: 'Update report' }).click();
  await expect(page.getByText('₹874.75', { exact: true })).toBeVisible();
  await expect(page.getByText('87.48%', { exact: true })).toBeVisible();
  await expect(page.getByText(/Category total: ₹125.25/)).toBeVisible();
  await page.getByRole('button', { name: /Food & Dining.*₹125.25/ }).click();
  await expect(page.getByText('Synthetic cafe', { exact: true })).toBeVisible();
  await expect(page.getByText('Synthetic income', { exact: true })).not.toBeVisible();
  await page.getByRole('button', { name: 'Your data', exact: true }).click();
  const downloaded = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Download ledger JSON' }).click();
  const file = await downloaded;
  const data: LedgerExport = JSON.parse(await fs.readFile(await file.path(), 'utf8'));
  expect(data.transactions).toHaveLength(2);
  expect(data.transactions.map((t) => t.amount).sort()).toEqual(['1000.00', '125.25']);
  await page.getByRole('checkbox', { name: /I have backed up/ }).check();
  await page.getByLabel('Type DELETE MY LOCAL DATA').fill('DELETE MY LOCAL DATA');
  await page.getByRole('button', { name: 'Permanently reset my workspace' }).click();
  await expect(page.getByText('No transactions found')).toBeVisible();
});

test('real backend: XLS import, repeated upload and exact report totals', async ({ page }) => {
  await page.goto('/');
  async function upload() {
    await page.getByRole('button', { name: 'Import statement', exact: true }).click();
    await page
      .getByLabel('Statement file')
      .setInputFiles(path.resolve('public/examples/synthetic-bank-report.xls'));
    await page.getByRole('button', { name: 'Upload for preview' }).click();
    await page.getByLabel('Account label', { exact: true }).fill('Synthetic XLS account');
    await expect(page.getByRole('combobox', { name: 'Date column', exact: true })).toHaveValue(
      'Transaction Date',
    );
    await expect(
      page.getByRole('combobox', { name: 'Description column', exact: true }),
    ).toHaveValue('Transaction Remarks');
    await expect(
      page.getByRole('combobox', { name: 'Debit / withdrawal column', exact: true }),
    ).toHaveValue('Withdrawal Amount(INR)');
    await expect(
      page.getByRole('combobox', { name: 'Credit / deposit column', exact: true }),
    ).toHaveValue('Deposit Amount(INR)');
    await page.getByRole('button', { name: 'Validate mapping' }).click();
    await page.getByRole('checkbox', { name: /I reviewed the inferred/ }).check();
    await page.getByRole('button', { name: 'Confirm import', exact: true }).click();
  }
  await upload();
  await expect(page.getByText('2 inserted', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Done', exact: true }).click();
  await expect(page.getByText(/Synthetic cafe.*continued synthetic narration/s)).toBeVisible();
  await upload();
  await expect(page.getByText('0 inserted', { exact: true })).toBeVisible();
  await expect(page.getByText('2 skipped', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Done', exact: true }).click();
  await page.getByRole('link', { name: /Dashboard/ }).click();
  await page.getByLabel('Report from').fill('2026-11-01');
  await page.getByLabel('Report to').fill('2026-11-30');
  await page.getByRole('button', { name: 'Update report' }).click();
  await expect(page.getByText('₹374.75', { exact: true })).toBeVisible();
  await expect(page.getByText('74.95%', { exact: true })).toBeVisible();
});
