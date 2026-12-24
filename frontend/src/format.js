const usd = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' });

/** 10000 -> "$100.00". Prices are integer cents, so dividing by 100 is exact enough for display. */
export function formatPriceCents(priceCents) {
  return usd.format(priceCents / 100);
}
