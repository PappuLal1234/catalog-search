# Catalog search

A focused, timeboxed (about 2 h) implementation of the **product search** part of the
[SearchHub greenfield specification](https://github.com/CW-Codewalnut/codewalnut-catalog-greenfield/blob/main/docs/SPEC.md):
a Spring Boot + MongoDB search API and a React + Bootstrap search page.
Login, admin visibility updates and deployment are **out of scope**, as instructed, so search is
unauthenticated. Built from scratch; the starter repository was not used.

| Part | Stack |
|---|---|
| `backend/` | Java 21, Spring Boot 3.5, Spring Data MongoDB (`MongoTemplate`), JUnit 5, Testcontainers |
| `frontend/` | React 19, Vite 6, Bootstrap 5, Vitest + Testing Library, Playwright |
| `docker-compose.yml` | MongoDB 7.0 |

## Run

Prerequisites: JDK 21, Maven 3.9+, Node 22, Docker.

```sh
docker compose up -d mongo
cd backend && mvn spring-boot:run         # :8080. On first start it creates indexes and seeds 50,007 products
cd frontend && npm ci && npm run dev      # http://localhost:5173 (proxies /api to :8080)
```

Try it: `curl 'http://localhost:8080/api/products/search?q=%20ALPHA%20&category=TOOLS&page=0&size=2'`

## Test

```sh
cd backend && mvn test        # unit + WebMvc tests (no Docker)
cd backend && mvn verify      # + ProductSearchIT: real MongoDB 7.0 with the full 50,007-doc seed (needs Docker)
cd frontend && npm test       # Vitest: components, hooks, API client
cd frontend && npx playwright install chromium && npm run test:e2e         # mocked-API browser journeys
cd frontend && E2E_LIVE=1 npm run test:e2e   # + live journeys (MongoDB + backend running)
```

## API

`GET /api/products/search?q=&category=&page=0&size=20` →
`{"items":[{"id","name","category","priceCents"}],"page","size","total","totalPages"}`

- `q`: trimmed and lower-cased (`Locale.ROOT`), then matched as a **literal prefix** of `nameKey`; at most 80 characters; blank matches all.
- `category`: `TOOLS` | `OFFICE` | `ELECTRONICS`, exact and case-sensitive; blank means all.
- `page` 0–1000 and `size` 1–100. Only active products are returned, sorted by `nameKey`, then `_id`.
- Invalid input returns **400** with an RFC 9457 problem detail: `{"title":"Invalid search request","errors":[{"field":"size","message":"must be between 1 and 100"}]}`. Unexpected errors return a generic 500, and nothing internal is leaked.

## Key decisions

- **Prefix matching uses a string range, not a regex.** `nameKey >= "alpha" AND nameKey < "alphb"`
  (`PrefixRange` increments the last code point, so it is correct for any Unicode input).
  Input is never interpreted, which makes `.*` and `A+B` literal, and the predicate is a plain index range.
- **Two compound indexes in equality, sort, range order**: `{active, nameKey, _id}` and
  `{active, category, nameKey, _id}`. Filtering, sorting and paging all run in MongoDB.
  `explain` shows `IXSCAN` with no in-memory `SORT`, and page 0 examines 20 documents for 20
  results, out of 50,007. Details, trade-offs (exact count, deep `skip`, keyset pagination):
  [docs/PERFORMANCE.md](docs/PERFORMANCE.md).
- **A page past the end skips the `find`.** When `offset >= total`, the service returns empty
  items with the unchanged total, without making MongoDB walk the skipped keys.
- **Validation lives in one pure value object** (`SearchCriteria.from`). It reports every
  invalid field at once and is unit tested without Spring. The controller only binds request
  values. Non-numeric `page`/`size` fail binding and are mapped to the same 400 format.
  `ApiExceptionHandler` extends `ResponseEntityExceptionHandler`, so 404/405 keep their status.
- **DTOs.** The page query projects only public fields, and `nameKey`/`active` never reach the
  response (a test asserts this).
- **UI request lifecycle.** The query is debounced by 300 ms. Each new search aborts the previous
  request, and any result from a superseded request is ignored, so a late response cannot
  overwrite newer results or the loading state. The page number is *derived* from the current
  (query, category), so changing either goes back to page 0 without an extra request for the
  old page. The previous results stay visible, dimmed, while the next page loads.
- **Seed.** 50,000 deterministic `Item NNNNN` rows (every 10th inactive, rotating categories)
  plus the 7 spec fixtures, inserted in batches of 5,000 when the collection is empty
  (`catalog.seed.enabled`).

## Tests

| Layer | What it proves |
|---|---|
| `SearchCriteriaTest`, `PrefixRangeTest`, `ProductQueryFactoryTest` | normalization (including the Turkish-locale trap), every validation boundary, range-bound correctness in UTF-8 order, the query uses no `$regex`, sort/skip/limit/projection |
| `ProductSearchServiceTest` | `totalPages` arithmetic, a page past the end keeps the total and skips the find, zero results |
| `ProductSearchControllerTest` (`@WebMvcTest`) | response shape, defaults, 400s for each invalid parameter (including `abc`, `1.5` and int overflow), 500 without leaks, unknown route stays 404 |
| `ProductSearchIT` (Testcontainers, full seed) | spec acceptance cases A3–A8 over HTTP, an exact active-only count, and `explain` assertions on index use, no SORT and docs examined |
| Vitest (19 tests) | debounce (one request), latest response wins with a deliberately late response, page reset on query/category change, Previous/Next limits, empty/400/500 states and retry, USD format, accessible labels |
| Playwright | mocked: search, filter and paging; rapid typing with a delayed stale response; visible failure and retry. Live (opt-in): A3, A4, broad paging |

### Results

| Suite | Result | Where it ran |
|---|---|---|
| Vitest | **19 / 19 passed** | development sandbox (Node 22) |
| Playwright, mocked journeys | **3 / 3 passed** (3 live skipped) | development sandbox (Google Chrome) |
| `npm run build` | passed | development sandbox |
| `mvn test` / `mvn verify` | _to be run: see PR description_ | — |

To check that the UI tests can actually fail, I broke the code on purpose: removing the
stale-response guard, removing the debounce, and not resetting the page each failed the
matching test, and the tests went green again after reverting.

## AI tools used and how I verified the output

I wrote this with **Claude** (Anthropic) as a coding agent: design discussion, code and test
drafts, and docs. How the output was checked:

- **Corrections made during review:** (1) the integration test first called `TestRestTemplate`
  with URI *templates*, which would double-encode `%20`/`%2B` and silently test the wrong input.
  It now sends raw `URI`s. (2) The "Turkish locale" test first only asserted on `"ITEM"` without
  changing the default locale, so it proved nothing. It now runs under `tr-TR`. (3) A catch-all
  `@ExceptionHandler(Exception.class)` would have turned 404/405 into 500s. The handler extends
  `ResponseEntityExceptionHandler`, and a test pins 404. (4) Resetting the page in a `useEffect`
  fires one extra request for the old page. The page is derived from the search key instead, and
  a test asserts no such request is made.
- **Design choices made deliberately:** a range query instead of an escaped regex (the spec
  forbids building regexes from input, and range bounds need no escaping); checks for
  supplementary characters and U+10FFFF in `PrefixRangeTest`; skipping the `find` past the last page.
- **What I verified by running it:** the frontend unit tests, the mutation checks above, the
  Playwright journeys in a real browser, the production build, and the benchmark script
  (against a stub server).
- **What is not verified yet:** the sandbox used for development could not download Maven
  dependencies or run Docker, so the **Java build and tests were written but not run there**.
  Their results come from a local run and are recorded in the PR description. Latency numbers
  in docs/PERFORMANCE.md are left blank until measured; none are made up.

## Limitations and next steps

- No auth or admin endpoints (out of scope). In the full spec, search would require a VIEWER or
  ADMIN JWT.
- Exact counts cost O(matches) for broad queries; deep pages cost O(offset). See
  docs/PERFORMANCE.md for caching, threshold counts and keyset pagination.
- Count and page queries run sequentially; they could run in parallel.
- The seeder assumes an empty collection or a complete seed; a partial seed is not repaired.
