import { useId, useState } from 'react';
import { CATEGORIES, PAGE_SIZE } from '../api/searchApi.js';
import { formatPriceCents } from '../format.js';
import { useDebouncedValue } from '../hooks/useDebouncedValue.js';
import { useProductSearch } from '../hooks/useProductSearch.js';

export const DEBOUNCE_MS = 300;
const MAX_QUERY_LENGTH = 80;

export default function SearchPage() {
  const queryId = useId();
  const categoryId = useId();
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('');
  const debouncedQuery = useDebouncedValue(query, DEBOUNCE_MS);

  // The page belongs to one (query, category) pair. When either changes, the stored page no
  // longer matches and we are back on page 0. Deriving it during render (instead of resetting it
  // in an effect) means the first request for a new search already asks for page 0.
  const searchKey = `${debouncedQuery.trim()}\u0000${category}`;
  const [pageState, setPageState] = useState({ key: searchKey, page: 0 });
  const page = pageState.key === searchKey ? pageState.page : 0;
  const goToPage = (next) => setPageState({ key: searchKey, page: next });

  const { status, data, error, retry } = useProductSearch({
    q: debouncedQuery.trim(), category, page, size: PAGE_SIZE
  });

  const loading = status === 'loading';
  const items = data?.items ?? [];
  const totalPages = data?.totalPages ?? 0;

  return (
    <main className="container py-4">
      <h1 className="h3 mb-4">Catalog Search</h1>

      <form className="row g-3 mb-3" role="search" onSubmit={(e) => e.preventDefault()}>
        <div className="col-12 col-md-8">
          <label htmlFor={queryId} className="form-label">Product name starts with</label>
          <input
            id={queryId}
            type="search"
            className="form-control"
            value={query}
            maxLength={MAX_QUERY_LENGTH}
            autoComplete="off"
            placeholder="e.g. Alpha"
            onChange={(e) => setQuery(e.target.value)}
          />
        </div>
        <div className="col-12 col-md-4">
          <label htmlFor={categoryId} className="form-label">Category</label>
          <select id={categoryId} className="form-select" value={category}
                  onChange={(e) => setCategory(e.target.value)}>
            <option value="">All categories</option>
            {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
          </select>
        </div>
      </form>

      <div aria-live="polite" className="mb-2 d-flex align-items-center gap-2" style={{ minHeight: '1.5rem' }}>
        {loading && (
          <>
            <span className="spinner-border spinner-border-sm" aria-hidden="true" />
            <span>Loading results…</span>
          </>
        )}
        {!loading && status === 'success' && (
          <span data-testid="result-count">
            {data.total.toLocaleString('en-US')} {data.total === 1 ? 'product' : 'products'} found
          </span>
        )}
      </div>

      {status === 'error' && (
        <div className="alert alert-danger d-flex flex-wrap align-items-center justify-content-between gap-2" role="alert">
          <span>{error?.message || 'Search failed. Please try again.'}</span>
          {error?.status !== 400 && (
            <button type="button" className="btn btn-sm btn-outline-danger" onClick={retry}>Retry</button>
          )}
        </div>
      )}

      {status === 'success' && items.length === 0 && (
        <div className="alert alert-secondary" role="status">
          {data.total > 0 ? 'This page is past the last result.' : 'No products match your search.'}
        </div>
      )}

      {items.length > 0 && (
        <div className="table-responsive" aria-busy={loading}>
          <table className={`table table-striped align-middle ${loading ? 'opacity-50' : ''}`}>
            <caption className="visually-hidden">Search results</caption>
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Category</th>
                <th scope="col" className="text-end">Price</th>
                <th scope="col" className="d-none d-sm-table-cell">ID</th>
              </tr>
            </thead>
            <tbody>
              {items.map((p) => (
                <tr key={p.id}>
                  <td>{p.name}</td>
                  <td>{p.category}</td>
                  <td className="text-end">{formatPriceCents(p.priceCents)}</td>
                  <td className="d-none d-sm-table-cell text-secondary small">{p.id}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {totalPages > 0 && (
        <nav aria-label="Search results pages" className="d-flex align-items-center justify-content-between gap-2">
          <button type="button" className="btn btn-outline-primary"
                  disabled={loading || page === 0} onClick={() => goToPage(page - 1)}>
            Previous
          </button>
          <span>Page {Math.min(page + 1, totalPages)} of {totalPages}</span>
          <button type="button" className="btn btn-outline-primary"
                  disabled={loading || page + 1 >= totalPages} onClick={() => goToPage(page + 1)}>
            Next
          </button>
        </nav>
      )}
    </main>
  );
}
