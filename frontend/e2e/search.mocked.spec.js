import { expect, test } from '@playwright/test';

// Browser journeys with the API mocked at the network layer, so timing (slow / failing
// responses) is deterministic. The UI code under test is the real app.

const product = (id, name, category = 'TOOLS', priceCents = 10000) => ({ id, name, category, priceCents });
const page = (items, { page = 0, size = 20, total = items.length } = {}) => ({
  items, page, size, total, totalPages: total === 0 ? 0 : Math.ceil(total / size)
});

async function mockSearch(browserPage, handler) {
  const seen = [];
  await browserPage.route('**/api/products/search?*', async (route) => {
    const params = new URL(route.request().url()).searchParams;
    seen.push(Object.fromEntries(params));
    const { status = 200, body, delayMs = 0 } = await handler(params);
    if (delayMs) await new Promise((r) => setTimeout(r, delayMs));
    await route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
      .catch(() => { /* request was aborted by the app: expected for superseded searches */ });
  });
  return seen;
}

test('search, filter by category and page through results', async ({ page: browserPage }) => {
  const seen = await mockSearch(browserPage, (params) => {
    const p = Number(params.get('page'));
    const q = params.get('q');
    if (q === 'alpha' && params.get('category') === 'TOOLS') {
      const all = [product('FIX-001', 'Alpha Drill'), product('FIX-002', 'Alpha Drill', 'TOOLS', 12000),
        product('FIX-003', 'Alpha Driver', 'TOOLS', 8500)];
      return { body: page(all.slice(p * 20, p * 20 + 20), { page: p, total: 3 }) };
    }
    return { body: page([product(`ITEM-${p}`, `Item page ${p}`)], { page: p, total: 45 }) };
  });

  await browserPage.goto('/');
  await expect(browserPage.getByText('Item page 0')).toBeVisible();
  await expect(browserPage.getByText('Page 1 of 3')).toBeVisible();

  await browserPage.getByRole('button', { name: 'Next' }).click();
  await expect(browserPage.getByText('Item page 1')).toBeVisible();

  await browserPage.getByLabel('Product name starts with').fill('alpha');
  await browserPage.getByLabel('Category').selectOption('TOOLS');

  const rows = browserPage.getByRole('row');
  await expect(rows).toHaveCount(4); // header + 3
  await expect(rows.nth(1)).toContainText('Alpha Drill');
  await expect(rows.nth(1)).toContainText('$100.00');
  await expect(rows.nth(3)).toContainText('Alpha Driver');
  await expect(browserPage.getByTestId('result-count')).toHaveText('3 products found');
  expect(seen.at(-1)).toMatchObject({ q: 'alpha', category: 'TOOLS', page: '0' });
});

test('rapid typing sends one request and a delayed older response never wins', async ({ page: browserPage }) => {
  const seen = await mockSearch(browserPage, (params) => {
    const q = params.get('q');
    if (q === 'a') return { delayMs: 1500, body: page([product('STALE', 'Stale result for a')]) };
    if (q === 'alpha') return { body: page([product('FIX-007', 'Alpha Notebook', 'OFFICE', 1300)]) };
    return { body: page([]) };
  });
  await browserPage.goto('/');
  await expect(browserPage.getByText('No products match your search.')).toBeVisible();
  const input = browserPage.getByLabel('Product name starts with');

  await input.pressSequentially('a');
  await expect.poll(() => seen.some((r) => r.q === 'a')).toBe(true); // slow request in flight
  await input.pressSequentially('lpha', { delay: 40 }); // faster than the debounce

  await expect(browserPage.getByText('Alpha Notebook')).toBeVisible();
  await browserPage.waitForTimeout(1800); // let the stale response's delay elapse
  await expect(browserPage.getByText('Stale result for a')).toHaveCount(0);
  await expect(browserPage.getByText('Alpha Notebook')).toBeVisible();
  expect(seen.filter((r) => ['al', 'alp', 'alph'].includes(r.q))).toEqual([]); // debounced
});

test('API failures and validation errors are visible to the user', async ({ page: browserPage }) => {
  let mode = 'fail';
  await mockSearch(browserPage, () => {
    if (mode === 'fail') return { status: 503, body: { title: 'Service Unavailable' } };
    return { body: page([product('FIX-001', 'Alpha Drill')]) };
  });
  await browserPage.goto('/');

  const alert = browserPage.getByRole('alert');
  await expect(alert).toContainText('Search failed (HTTP 503)');
  mode = 'ok';
  await alert.getByRole('button', { name: 'Retry' }).click();
  await expect(browserPage.getByText('Alpha Drill')).toBeVisible();
  await expect(browserPage.getByRole('alert')).toHaveCount(0);
});
