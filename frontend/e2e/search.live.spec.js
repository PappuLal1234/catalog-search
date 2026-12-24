import { expect, test } from '@playwright/test';

// Full-stack journeys against the real API + MongoDB seed. Opt in with E2E_LIVE=1
// after starting MongoDB and the backend (see README).
test.skip(!process.env.E2E_LIVE, 'set E2E_LIVE=1 with the backend running');

test('A3: trimmed, upper-case prefix with category finds exactly the active Alpha tools', async ({ page }) => {
  await page.goto('/');
  await page.getByLabel('Product name starts with').fill('  ALPHA ');
  await page.getByLabel('Category').selectOption('TOOLS');

  await expect(page.getByTestId('result-count')).toHaveText('3 products found');
  const ids = page.locator('tbody tr td:last-child');
  await expect(ids).toHaveText(['FIX-001', 'FIX-002', 'FIX-003']);
});

test('A4: regex characters are literal', async ({ page }) => {
  await page.goto('/');
  const input = page.getByLabel('Product name starts with');

  await input.fill('A+B');
  await expect(page.locator('tbody tr td:last-child')).toHaveText(['FIX-005']);

  await input.fill('.*');
  await expect(page.getByText('No products match your search.')).toBeVisible();
});

test('broad search pages through the seeded catalog on the server', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByTestId('result-count')).toHaveText('45,006 products found');
  await expect(page.locator('tbody tr')).toHaveCount(20);
  await page.getByRole('button', { name: 'Next' }).click();
  await expect(page.getByText('Page 2 of 2251')).toBeVisible();
});
