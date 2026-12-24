export const CATEGORIES = ['TOOLS', 'OFFICE', 'ELECTRONICS'];
export const PAGE_SIZE = 20;

/** Error with the HTTP status and any field errors from the API's problem-detail body. */
export class ApiError extends Error {
  constructor(status, message, fieldErrors = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

export function buildSearchUrl({ q = '', category = '', page = 0, size = PAGE_SIZE }) {
  const params = new URLSearchParams({ q, category, page: String(page), size: String(size) });
  return `/api/products/search?${params}`;
}

/**
 * Calls the search API. Paging is always done by the server; this fetches exactly one page.
 * Rejects with ApiError for non-2xx responses and with an AbortError if `signal` aborts.
 */
export async function searchProducts(params, signal) {
  const response = await fetch(buildSearchUrl(params), { signal, headers: { Accept: 'application/json' } });
  if (!response.ok) {
    throw await toApiError(response);
  }
  return response.json();
}

async function toApiError(response) {
  let body = null;
  try {
    body = await response.json();
  } catch {
    // not JSON (e.g. a proxy error page); fall back to a generic message
  }
  const fieldErrors = Array.isArray(body?.errors) ? body.errors : [];
  if (response.status === 400) {
    const details = fieldErrors.map((e) => `${e.field} ${e.message}`).join('; ');
    return new ApiError(400, details ? `Invalid search: ${details}.` : 'Invalid search.', fieldErrors);
  }
  return new ApiError(response.status, `Search failed (HTTP ${response.status}). Please try again.`);
}
