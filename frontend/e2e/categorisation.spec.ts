import type { Transaction, MerchantRule } from '../src/shared/types/ledger';
import { transaction } from '../src/test/fixtures/ledger';
import { test, expect } from '@playwright/test';
test('reviews a transaction, saves a rule and protects manual choices', async ({ page }) => {
  let row: Transaction = transaction({
    id: 't1',
    transactionDate: '2026-12-01',
    amount: '50.00',
    currency: 'INR',
    type: 'EXPENSE',
    description: 'UPI/DR/FAKE12345/ODD SHOP/fake@bank',
    merchant: 'ODD SHOP',
    categoryId: null,
    needsReview: true,
    categorisationSource: 'UNRESOLVED',
    manualLocked: false,
  });
  let rules: MerchantRule[] = [];
  let reviewFilter = false;
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request(),
      url = new URL(req.url());
    if (url.pathname.endsWith('/categories'))
      return route.fulfill({ json: [{ id: 'c1', name: 'Groceries', type: 'EXPENSE' }] });
    if (url.pathname.endsWith('/category')) {
      const body = req.postDataJSON();
      expect(body.saveRule).toBe(true);
      expect(body.merchant).toBe('Friendly Grocer');
      row = {
        ...row,
        merchant: body.merchant,
        categoryId: 'c1',
        categoryName: 'Groceries',
        needsReview: false,
        categorisationSource: 'MANUAL',
        categorisationConfidence: 1,
        manualLocked: true,
      };
      rules = [
        {
          id: 'r1',
          merchant: 'Friendly Grocer',
          matchMerchant: 'odd shop',
          type: 'EXPENSE',
          categoryName: 'Groceries',
          categoryId: 'c1',
        },
      ];
      return route.fulfill({ json: row });
    }
    if (url.pathname.endsWith('/recategorise')) {
      expect(req.postDataJSON().overrideManual).toBe(false);
      return route.fulfill({ json: row });
    }
    if (url.pathname === '/api/v1/merchant-rules') return route.fulfill({ json: rules });
    if (url.pathname.endsWith('/merchant-rules/r1') && req.method() === 'DELETE') {
      rules = [];
      return route.fulfill({ status: 204 });
    }
    if (url.searchParams.get('needsReview') === 'true') reviewFilter = true;
    const content = url.searchParams.get('needsReview') === 'true' && !row.needsReview ? [] : [row];
    return route.fulfill({
      json: {
        content,
        page: 0,
        size: 20,
        totalElements: content.length,
        totalPages: 1,
        first: true,
        last: true,
      },
    });
  });
  await page.goto('/');
  await page.getByRole('button', { name: 'Review ' + row.description, exact: true }).click();
  await expect(page.getByRole('dialog').getByText(row.description, { exact: true })).toBeVisible();
  await page.getByLabel('Merchant', { exact: true }).fill('Friendly Grocer');
  await page.getByRole('combobox', { name: 'Correct category' }).selectOption('c1');
  await page.getByRole('checkbox', { name: /Save a reusable/ }).check();
  await page.getByRole('button', { name: 'Save correction' }).click();
  await expect(page.getByText('MANUAL · 100% · Protected')).toBeVisible();
  await page.getByRole('button', { name: 'Review ' + row.description, exact: true }).click();
  await expect(
    page.getByText('This category is manually confirmed and protected from automatic rules.'),
  ).toBeVisible();
  await page.getByRole('button', { name: 'Re-run automatic rules' }).click();
  await page.getByRole('button', { name: 'Merchant rules', exact: true }).click();
  await expect(page.getByRole('cell', { name: 'odd shop', exact: true })).toBeVisible();
  await page.screenshot({
    path: `test-results/merchant-rules-${test.info().project.name}.png`,
    fullPage: true,
  });
  await page.getByRole('button', { name: 'Remove rule for Friendly Grocer' }).click();
  await page.getByRole('button', { name: 'Cancel removal' }).click();
  await page.getByRole('button', { name: 'Close rules' }).click();
  await page.getByRole('button', { name: 'Needs review only', exact: true }).click();
  await expect(page.getByText('No transactions found')).toBeVisible();
  expect(reviewFilter).toBe(true);
});
