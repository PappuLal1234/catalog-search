package com.searchhub.catalog.product.search;

import com.searchhub.catalog.product.api.ProductSearchResponse;
import com.searchhub.catalog.product.api.ProductSummary;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProductSearchService {

    private final ProductSearchRepository repository;

    public ProductSearchService(ProductSearchRepository repository) {
        this.repository = repository;
    }

    public ProductSearchResponse search(SearchCriteria criteria) {
        long total = repository.count(criteria);

        // A valid page past the end returns no items. Skip the find in that case so a deep page
        // never makes MongoDB walk (and throw away) up to 100,000 index keys.
        List<ProductSummary> items = criteria.offset() >= total
                ? List.of()
                : repository.findPage(criteria).stream().map(ProductSummary::from).toList();

        return new ProductSearchResponse(items, criteria.page(), criteria.size(), total,
                totalPages(total, criteria.size()));
    }

    static int totalPages(long total, int size) {
        if (total <= 0) {
            return 0;
        }
        return (int) ((total + size - 1) / size);
    }
}
