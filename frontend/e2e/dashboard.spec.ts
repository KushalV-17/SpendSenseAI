import { test, expect } from '@playwright/test';
import { reportFixture, recent } from '../src/test/fixtures/reports';
test('dashboard reconciles synthetic totals and opens a scoped ledger', async ({ page }) => {
  const ledger: URLSearchParams[] = [];
  await page.route('**/api/v1/**', (route) => {
    const url = new URL(route.request().url());
    if (url.pathname.endsWith('/categories'))
      return route.fulfill({ json: [{ id: 'grocery', name: 'Groceries', type: 'EXPENSE' }] });
    if (url.pathname.includes('/reports/'))
      return route.fulfill({ json: reportFixture(url.pathname.split('/').pop()) });
    ledger.push(url.searchParams);
    return route.fulfill({ json: recent });
  });
  await page.goto('/#dashboard');
  await expect(page.getByText('₹1,149.90', { exact: true })).toBeVisible();
  await expect(page.getByText(/Category total: ₹350.40/)).toBeVisible();
  await expect(page.getByText(/Period income ₹1,500.30 · expenses ₹350.40/)).toBeVisible();
  await page.getByLabel('Period', { exact: true }).selectOption('custom');
  await page.getByLabel('Report from').fill('2026-11-01');
  await page.getByLabel('Report to').fill('2026-11-30');
  await page.getByRole('button', { name: 'Update report' }).click();
  await expect(page.getByText('₹1,149.90', { exact: true })).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
  await page.screenshot({
    path: `test-results/dashboard-${test.info().project.name}.png`,
    fullPage: true,
  });
  await page.getByRole('button', { name: /Groceries\s*₹300.15/ }).click();
  await expect(page.getByRole('heading', { name: 'Your transactions' })).toBeVisible();
  expect(
    ledger.some(
      (q) =>
        q.get('categoryId') === 'grocery' &&
        q.get('currency') === 'INR' &&
        q.get('type') === 'EXPENSE' &&
        q.get('from') === '2026-11-01',
    ),
  ).toBe(true);
});
