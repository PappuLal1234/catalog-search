#!/usr/bin/env node
// Sequential latency benchmark for the search API (Node 18+, no dependencies).
// Usage: node scripts/benchmark.mjs [--runs 60] [--warmup 5] [--q ""] [--category ""] [--size 20]
// Start MongoDB and the backend first. Reports p50/p95/max in milliseconds.
const args = Object.fromEntries(
  process.argv.slice(2).reduce((pairs, arg, i, all) => (arg.startsWith('--') ? [...pairs, [arg.slice(2), all[i + 1]]] : pairs), [])
);
const runs = Number(args.runs ?? 60);
const warmup = Number(args.warmup ?? 5);
const size = Number(args.size ?? 20);
const base = process.env.API_URL ?? 'http://localhost:8080';
const params = new URLSearchParams({ q: args.q ?? '', category: args.category ?? '', page: '0', size: String(size) });
const url = `${base}/api/products/search?${params}`;

const times = [];
let total;
for (let i = 0; i < warmup + runs; i++) {
  const start = performance.now();
  const res = await fetch(url);
  const body = await res.json();
  const ms = performance.now() - start;
  if (!res.ok) throw new Error(`HTTP ${res.status}: ${JSON.stringify(body)}`);
  if (total !== undefined && body.total !== total) throw new Error('Unstable total between runs');
  total = body.total;
  if (i >= warmup) times.push(ms);
}
times.sort((a, b) => a - b);
const pct = (p) => times[Math.ceil(times.length * p) - 1];
const round = (n) => Math.round(n * 100) / 100;
console.log(JSON.stringify({
  url, runs, warmup, total, returned: Math.min(size, total),
  p50_ms: round(pct(0.5)), p95_ms: round(pct(0.95)), max_ms: round(times.at(-1))
}, null, 2));
