package com.searchhub.catalog.product.seed;

import com.searchhub.catalog.product.domain.Category;
import com.searchhub.catalog.product.domain.Product;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

/** Deterministic seed: 50,000 generated "Item" rows plus the 7 fixtures from the specification. */
public final class ProductSeedData {

    public static final int GENERATED_COUNT = 50_000;

    public static final List<Product> FIXTURES = List.of(
            product("FIX-001", "Alpha Drill", Category.TOOLS, 10_000, true),
            product("FIX-002", "Alpha Drill", Category.TOOLS, 12_000, true),
            product("FIX-003", "Alpha Driver", Category.TOOLS, 8_500, true),
            product("FIX-004", "Alpha Hidden", Category.TOOLS, 5_000, false),
            product("FIX-005", "A+B Adapter", Category.ELECTRONICS, 1_999, true),
            product("FIX-006", "AB Adapter", Category.ELECTRONICS, 2_499, true),
            product("FIX-007", "Alpha Notebook", Category.OFFICE, 450, true));

    private static final Category[] CATEGORIES = Category.values();

    private ProductSeedData() {
    }

    /**
     * Generated row {@code n} (1-based). Every 10th row is inactive so the active filter matters
     * on the broad query; categories rotate; prices are spread pseudo-randomly but reproducibly.
     */
    public static Product generated(int n) {
        String suffix = String.format(Locale.ROOT, "%05d", n);
        return product("ITEM-" + suffix, "Item " + suffix, CATEGORIES[n % CATEGORIES.length],
                100 + (int) ((n * 7_919L) % 99_900), n % 10 != 0);
    }

    public static List<Product> generatedBatch(int fromInclusive, int toInclusive) {
        return IntStream.rangeClosed(fromInclusive, toInclusive).mapToObj(ProductSeedData::generated).toList();
    }

    public static Product product(String id, String name, Category category, int priceCents, boolean active) {
        return new Product(id, name, name.toLowerCase(Locale.ROOT), category, priceCents, active);
    }
}
