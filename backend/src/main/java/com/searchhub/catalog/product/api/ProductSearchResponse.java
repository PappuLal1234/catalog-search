package com.searchhub.catalog.product.api;

import java.util.List;

public record ProductSearchResponse(List<ProductSummary> items, int page, int size, long total, int totalPages) {
}
