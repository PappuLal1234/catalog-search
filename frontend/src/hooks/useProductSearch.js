import { useCallback, useEffect, useState } from 'react';
import { searchProducts } from '../api/searchApi.js';

/**
 * Fetches one page of results whenever the parameters change.
 *
 * Latest request wins: each run aborts the previous request, and the result of a superseded
 * request is ignored even if it resolves anyway (for example, a fetch that ignores the abort
 * signal). So a slow, older response can never overwrite newer results or the loading state.
 * The previous page stays on screen while the next one loads, so the table does not flash.
 */
export function useProductSearch({ q, category, page, size }) {
  const [state, setState] = useState({ status: 'loading', data: null, error: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setState((prev) => ({ ...prev, status: 'loading', error: null }));

    searchProducts({ q, category, page, size }, controller.signal)
      .then((data) => {
        if (!controller.signal.aborted) {
          setState({ status: 'success', data, error: null });
        }
      })
      .catch((error) => {
        if (!controller.signal.aborted) {
          setState((prev) => ({ ...prev, status: 'error', error }));
        }
      });

    return () => controller.abort();
  }, [q, category, page, size, attempt]);

  const retry = useCallback(() => setAttempt((n) => n + 1), []);
  return { ...state, retry };
}
