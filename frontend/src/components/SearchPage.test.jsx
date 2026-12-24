import { act, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import SearchPage, { DEBOUNCE_MS } from './SearchPage.jsx';

const product = (id, name, category = 'TOOLS', priceCents = 10000) => ({ id, name, category, priceCents });
const page = (items, { page = 0, size = 20, total = items.length } = {}) => ({
  items, page, size, total, totalPages: total === 0 ? 0 : Math.ceil(total / size)
});
const json = (body, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

/** Promise we resolve by hand, to simulate a slow response. */
function deferred() {
  let resolve;
  const promise = new Promise((r) => { resolve = r; });
  return { promise, resolve };
}

let fetchMock;
const requests = () => fetchMock.mock.calls.map(([url]) => new URL(url, 'http://localhost').searchParams);
const lastRequest = () => requests().at(-1);

/** Routes each request to `handler(params)`, which returns a body, or a Response / Promise of one. */
function mockApi(handler) {
  fetchMock = vi.fn(async (url) => {
    const result = await handler(new URL(url, 'http://localhost').searchParams);
    return result instanceof Response ? result : json(result);
  });
  vi.stubGlobal('fetch', fetchMock);
}

async function settle() {
  // Let the debounce timer fire and pending promises resolve.
  await act(() => vi.advanceTimersByTimeAsync(DEBOUNCE_MS));
}

function setup() {
  const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime.bind(vi) });
  render(<SearchPage />);
  return {
    user,
    queryInput: screen.getByLabelText('Product name starts with'),
    categorySelect: screen.getByLabelText('Category')
  };
}

beforeEach(() => vi.useFakeTimers({ shouldAdvanceTime: true }));
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('SearchPage', () => {
  it('loads the first page of all active products and shows prices in USD', async () => {
    mockApi(() => page([product('FIX-001', 'Alpha Drill', 'TOOLS', 10000)], { total: 45006 }));
    setup();

    expect(await screen.findByText('Alpha Drill')).toBeInTheDocument();
    expect(screen.getByText('$100.00')).toBeInTheDocument();
    expect(screen.getByTestId('result-count')).toHaveTextContent('45,006 products found');
    expect(screen.getByText('Page 1 of 2251')).toBeInTheDocument();
    expect(Object.fromEntries(lastRequest())).toEqual({ q: '', category: '', page: '0', size: '20' });
  });

  it('debounces typing into a single request for the final text', async () => {
    mockApi((params) => page(params.get('q') ? [product('FIX-001', 'Alpha Drill')] : []));
    const { user, queryInput } = setup();
    await settle();
    expect(fetchMock).toHaveBeenCalledTimes(1);

    await user.type(queryInput, 'alpha');
    expect(fetchMock).toHaveBeenCalledTimes(1); // nothing sent while typing

    await settle();
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(lastRequest().get('q')).toBe('alpha');
    expect(await screen.findByText('Alpha Drill')).toBeInTheDocument();
  });

  it('keeps the newest results when an older response arrives late', async () => {
    const slowAl = deferred();
    mockApi((params) => {
      if (params.get('q') === 'al') return slowAl.promise;
      if (params.get('q') === 'alpha') return page([product('FIX-007', 'Alpha Notebook', 'OFFICE', 1300)]);
      return page([]);
    });
    const { user, queryInput } = setup();
    await settle();

    await user.type(queryInput, 'al');
    await settle(); // request for "al" is now in flight and will be slow
    await user.type(queryInput, 'pha');
    await settle(); // request for "alpha" answers immediately

    expect(await screen.findByText('Alpha Notebook')).toBeInTheDocument();

    // The stale "al" response finally arrives: it must not replace the newer results.
    await act(async () => slowAl.resolve(json(page([product('X-1', 'Stale Result')]))));
    expect(screen.queryByText('Stale Result')).not.toBeInTheDocument();
    expect(screen.getByText('Alpha Notebook')).toBeInTheDocument();
    expect(screen.queryByText('Loading results…')).not.toBeInTheDocument();

    // The superseded request was also aborted.
    expect(fetchMock.mock.calls[1][1].signal.aborted).toBe(true);
  });

  it('pages with Previous/Next and disables them at the ends', async () => {
    mockApi((params) => {
      const p = Number(params.get('page'));
      return page([product(`ID-${p}`, `Item on page ${p}`)], { page: p, size: 20, total: 41 });
    });
    const { user } = setup();
    expect(await screen.findByText('Item on page 0')).toBeInTheDocument();

    const previous = screen.getByRole('button', { name: 'Previous' });
    const next = screen.getByRole('button', { name: 'Next' });
    expect(previous).toBeDisabled();

    await user.click(next);
    expect(await screen.findByText('Item on page 1')).toBeInTheDocument();
    await user.click(next);
    expect(await screen.findByText('Item on page 2')).toBeInTheDocument();
    expect(screen.getByText('Page 3 of 3')).toBeInTheDocument();
    expect(next).toBeDisabled();

    await user.click(previous);
    expect(await screen.findByText('Item on page 1')).toBeInTheDocument();
  });

  it('goes back to page 0 when the category changes', async () => {
    mockApi((params) => page([product('A', 'Item')], { page: Number(params.get('page')), total: 100 }));
    const { user, categorySelect } = setup();
    await screen.findByText('Page 1 of 5');

    await user.click(screen.getByRole('button', { name: 'Next' }));
    await screen.findByText('Page 2 of 5');
    expect(lastRequest().get('page')).toBe('1');

    await user.selectOptions(categorySelect, 'OFFICE');
    await screen.findByText('Page 1 of 5');
    expect(lastRequest().get('category')).toBe('OFFICE');
    expect(lastRequest().get('page')).toBe('0');
    // No request was made for the new category on the old page.
    expect(requests().some((r) => r.get('category') === 'OFFICE' && r.get('page') !== '0')).toBe(false);
  });

  it('goes back to page 0 when the query changes', async () => {
    mockApi((params) => page([product('A', 'Item')], { page: Number(params.get('page')), total: 100 }));
    const { user, queryInput } = setup();
    await screen.findByText('Page 1 of 5');
    await user.click(screen.getByRole('button', { name: 'Next' }));
    await screen.findByText('Page 2 of 5');

    await user.type(queryInput, 'item');
    await settle();

    expect(lastRequest().get('q')).toBe('item');
    expect(lastRequest().get('page')).toBe('0');
    expect(await screen.findByText('Page 1 of 5')).toBeInTheDocument();
  });

  it('shows a clear empty state when nothing matches', async () => {
    mockApi(() => page([]));
    setup();

    expect(await screen.findByText('No products match your search.')).toBeInTheDocument();
    expect(screen.getByTestId('result-count')).toHaveTextContent('0 products found');
    expect(screen.queryByRole('button', { name: 'Next' })).not.toBeInTheDocument();
  });

  it('shows validation errors from the API without a retry button', async () => {
    mockApi(() => json({ status: 400, errors: [{ field: 'q', message: 'must be at most 80 characters after trimming' }] }, 400));
    setup();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Invalid search: q must be at most 80 characters after trimming.');
    expect(within(alert).queryByRole('button', { name: 'Retry' })).not.toBeInTheDocument();
  });

  it('shows server failures visibly and can retry', async () => {
    let fail = true;
    mockApi(() => (fail ? json({ title: 'Internal server error' }, 500) : page([product('FIX-001', 'Alpha Drill')])));
    const { user } = setup();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Search failed (HTTP 500). Please try again.');

    fail = false;
    await user.click(within(alert).getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('Alpha Drill')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('labels its controls for assistive technology', () => {
    mockApi(() => page([]));
    setup();

    expect(screen.getByRole('search')).toBeInTheDocument();
    expect(screen.getByRole('searchbox', { name: 'Product name starts with' })).toBeInTheDocument();
    expect(screen.getByRole('combobox', { name: 'Category' })).toBeInTheDocument();
  });
});
