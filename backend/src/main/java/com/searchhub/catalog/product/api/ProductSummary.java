package com.searchhub.catalog.product.api;

import com.searchhub.catalog.product.domain.Category;
import com.searchhub.catalog.product.domain.Product;

/** Public view of a product. Internal fields (nameKey, active) are deliberately absent. */
public record ProductSummary(String id, String name, Category category, int priceCents) {

    public static ProductSummary from(Product product) {
        return new ProductSummary(product.getId(), product.getName(), product.getCategory(),
                product.getPriceCents());
    }
}
