# Search performance notes

## Query shape

Every search runs two queries with the same filter:

```js
filter = { active: true, [category: "TOOLS"], [nameKey: { $gte: "alpha", $lt: "alphb" }] }
db.products.countDocuments(filter)                                   // exact total
db.products.find(filter, { name: 1, category: 1, priceCents: 1 })
           .sort({ nameKey: 1, _id: 1 }).skip(page * size).limit(size) // one page
```

The prefix is a **string range, not a regex**. `[prefix, prefix with its last code point + 1)`
contains exactly the strings that start with `prefix` under MongoDB's default binary (UTF-8 byte)
string order. User input is treated purely as data (`.*` and `A+B` are literal), and the
predicate is a plain index range. An anchored, case-sensitive regex like `^alpha` would also use
the index. The spec rules out building regexes from user input, and the range has no escaping
edge cases.

## Indexes

| Index | Serves | Why this key order |
|---|---|---|
| `{active: 1, nameKey: 1, _id: 1}` | no category filter (including the blank "browse all" query) | Equality (`active`), then the sort keys. The nameKey prefix range is a contiguous slice of the sort order. |
| `{active: 1, category: 1, nameKey: 1, _id: 1}` | category filter | Same, with the second equality before the sort keys. |

Both follow the equality, sort, range rule, so the winning plan is `IXSCAN → FETCH → LIMIT/SKIP`
with **no in-memory `SORT` stage**. For page 0 MongoDB reads about `limit` keys and `limit`
documents, however many products match.

`_id` is in the index because the sort uses it as a tie-breaker (FIX-001 and FIX-002 have the
same name). Without it, MongoDB would have to sort ties in memory, and page order could vary
between requests.

**Alternatives considered**
- *Partial indexes* (`{nameKey: 1, _id: 1}` with `partialFilterExpression: {active: true}`):
  smaller, because hidden products are not indexed. Rejected for now: they are only used when the
  query contains `active: true` exactly, which is fragile if the filter changes. Worth it if hidden
  products become a large share.
- *One index `{active, nameKey, _id}` plus filtering category after the fetch*: fewer indexes, but
  a rare category would examine many documents for each one returned.
- *Covered queries* (add `name, category, priceCents` to the index): would remove the FETCH
  stage, at the cost of a much larger index. Not needed at this size.

## Evidence (automated)

`ProductSearchIT` runs `explain("executionStats")` on the real query, using the full 50,007
documents in MongoDB 7.0 (Testcontainers), and asserts:

| Case | Asserted |
|---|---|
| Broad, page 0, size 20 | `IXSCAN` on `active_nameKey_id`, no `SORT`/`COLLSCAN`, docs examined = 20, keys examined ≤ 21 |
| `q="item 1"`, `OFFICE` | `IXSCAN` on `active_category_nameKey_id`, no `SORT`, docs examined = returned |
| Broad, page 1000 | no `SORT`, keys examined ≥ 20,000: skip cost grows with the offset |

The test prints each plan summary (`explain ... -> PlanSummary[...]`) to its output.

## Latency

```sh
docker compose up -d mongo && (cd backend && mvn spring-boot:run)   # wait for "Seeded 50007 products"
node scripts/benchmark.mjs --runs 60 --warmup 5                     # broad query
node scripts/benchmark.mjs --runs 60 --warmup 5 --q item --category TOOLS
```

| Machine | Query | Runs | total | p50 ms | p95 ms | max ms |
|---|---|---|---|---|---|---|
| _not yet measured: fill in from your own run_ | | | | | | |

These are diagnostic numbers for one machine, not a hardware-independent target (goal: warm
p95 ≤ 200 ms).

## Trade-offs

- **Exact count.** `countDocuments` walks every matching index key. For the broad query that is
  about 45,000 keys: still an index-only count, but it is the most expensive part of a broad
  search, and it grows linearly with the catalog. Options if it becomes a problem: cache counts
  per (prefix, category) for a short time, show "10,000+" past a threshold, or use
  `estimatedDocumentCount` for the unfiltered case (it ignores `active`, so it would be
  inexact).
- **Deep pages.** `skip` is applied while walking the index, so page *n* costs O(n × size) keys.
  The spec caps it (page ≤ 1000, size ≤ 100, so at most 100,000 keys). The service also skips
  the `find` when the offset is already past `total`, so an empty deep page costs only the count.
  The scalable alternative is **keyset (cursor) pagination**: `nameKey > lastKey OR (nameKey ==
  lastKey AND _id > lastId)`, which costs O(size) at any depth. It does not allow jumping to an
  arbitrary page number, which the contract requires.
- **Two round trips.** Count and page are sequential. A `$facet` aggregation could return both in
  one call, but `$facet` cannot use an index for its sub-pipelines in the same way and is harder
  to explain. Running the two queries in parallel would be a simple next step.
