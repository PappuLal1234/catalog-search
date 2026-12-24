import { describe, expect, it } from 'vitest';
import { formatPriceCents } from './format.js';

describe('formatPriceCents', () => {
  it.each([
    [10000, '$100.00'],
    [1999, '$19.99'],
    [5, '$0.05'],
    [0, '$0.00'],
    [123456789, '$1,234,567.89']
  ])('%i cents -> %s', (cents, expected) => {
    expect(formatPriceCents(cents)).toBe(expected);
  });
});
