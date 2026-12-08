import { test, expect } from '@playwright/test';
test('manages a synthetic transaction from the browser', async ({ page }) => {
  let rows: Record<string, unknown>[] = [];
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request(),
      url = new URL(req.url());
    if (url.pathname.endsWith('/categories'))
      return route.fulfill({ json: [{ id: 'cat', name: 'Groceries', type: 'EXPENSE' }] });
    if (req.method() === 'POST')
      rows = [
        {
          ...req.postDataJSON(),
          id: 'tx',
          currency: 'INR',
          needsReview: false,
          categoryName: 'Groceries',
        },
      ];
    if (req.method() === 'PUT') rows = [{ ...rows[0], ...req.postDataJSON() }];
    if (req.method() === 'DELETE') {
      rows = [];
      return route.fulfill({ status: 204 });
    }
    return route.fulfill({
      json:
        req.method() === 'GET'
          ? {
              content: rows,
              page: 0,
              size: 20,
              totalElements: rows.length,
              totalPages: rows.length ? 1 : 0,
              first: true,
              last: true,
            }
          : rows[0],
    });
  });
  await page.goto('/');
  await expect(page.getByText('No transactions found')).toBeVisible();
  await page.getByRole('button', { name: 'Add transaction' }).click();
  await page.getByLabel('Amount (INR)').fill('425.50');
  await page.getByLabel('Description', { exact: true }).fill('Weekly shop');
  await page
    .getByRole('dialog')
    .getByRole('combobox', { name: 'Category', exact: true })
    .selectOption('cat');
  await page.getByRole('button', { name: 'Save transaction' }).click();
  await expect(page.getByText('Weekly shop', { exact: true })).toBeVisible();
  await expect(page.getByText('₹425.50', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Edit Weekly shop' }).click();
  await page.getByLabel('Description', { exact: true }).fill('Updated shop');
  await page.getByRole('button', { name: 'Save transaction' }).click();
  await expect(page.getByText('Updated shop', { exact: true })).toBeVisible();
  await page.screenshot({
    path: `test-results/ledger-${test.info().project.name}.png`,
    fullPage: true,
  });
  const overflow = await page.evaluate(() => ({
    width: innerWidth,
    scroll: document.documentElement.scrollWidth,
    elements: [...document.querySelectorAll('body *')]
      .filter(
        (el) =>
          el.getBoundingClientRect().right > innerWidth &&
          getComputedStyle(el).position !== 'absolute',
      )
      .slice(0, 20)
      .map((el) => ({
        tag: el.tagName,
        cls: el.className,
        right: el.getBoundingClientRect().right,
        width: el.getBoundingClientRect().width,
      })),
  }));
  expect(overflow.scroll, JSON.stringify(overflow)).toBeLessThanOrEqual(overflow.width);
  await page.screenshot({
    path: `test-results/ledger-${test.info().project.name}.png`,
    fullPage: true,
  });
  await page.getByRole('button', { name: 'Delete Updated shop' }).click();
  await expect(page.getByRole('dialog')).toContainText('cannot be undone');
  await page.getByRole('button', { name: 'Cancel', exact: true }).click();
  await expect(page.getByText('Updated shop', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Delete Updated shop' }).click();
  await page.getByRole('button', { name: 'Delete transaction', exact: true }).click();
  await expect(page.getByText('No transactions found')).toBeVisible();
});
