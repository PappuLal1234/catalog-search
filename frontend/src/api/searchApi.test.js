import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, buildSearchUrl, searchProducts } from './searchApi.js';

const json = (body, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

afterEach(() => vi.unstubAllGlobals());

describe('buildSearchUrl', () => {
  it('encodes regex and URL metacharacters as plain text', () => {
    const url = new URL(buildSearchUrl({ q: 'A+B .*&x', category: 'TOOLS', page: 1, size: 2 }), 'http://x');
    expect(url.pathname).toBe('/api/products/search');
    expect(url.searchParams.get('q')).toBe('A+B .*&x');
    expect(url.searchParams.get('category')).toBe('TOOLS');
    expect(url.searchParams.get('page')).toBe('1');
    expect(url.searchParams.get('size')).toBe('2');
  });
});

describe('searchProducts', () => {
  it('returns the parsed page and forwards the abort signal', async () => {
    const page = { items: [], page: 0, size: 20, total: 0, totalPages: 0 };
    const fetchMock = vi.fn().mockResolvedValue(json(page));
    vi.stubGlobal('fetch', fetchMock);
    const controller = new AbortController();

    await expect(searchProducts({ q: 'alpha' }, controller.signal)).resolves.toEqual(page);
    expect(fetchMock.mock.calls[0][1].signal).toBe(controller.signal);
  });

  it('turns a 400 problem detail into a readable ApiError', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({
      status: 400, errors: [{ field: 'size', message: 'must be between 1 and 100' }]
    }, 400)));

    const error = await searchProducts({ size: 0 }).catch((e) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(400);
    expect(error.message).toBe('Invalid search: size must be between 1 and 100.');
  });

  it('handles non-JSON server errors without leaking the body', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('<html>Bad gateway</html>', { status: 502 })));

    const error = await searchProducts({}).catch((e) => e);
    expect(error.status).toBe(502);
    expect(error.message).toBe('Search failed (HTTP 502). Please try again.');
  });
});
