package com.searchhub.catalog.product.search;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/**
 * Builds the MongoDB queries for a search. Kept separate (and free of I/O) so the exact query
 * shape can be unit tested and explained against a real database in integration tests.
 *
 * <p>Query shape: {@code {active: true, [category: X], [nameKey: {$gte: p, $lt: next(p)}]}},
 * sorted by {@code {nameKey: 1, _id: 1}}. That matches the indexes created in
 * {@code ProductIndexInitializer} in equality-sort-range order, so MongoDB can walk the index
 * in order, stop after skip+limit keys, and never sort in memory.
 */
public final class ProductQueryFactory {

    public static final String FIELD_ACTIVE = "active";
    public static final String FIELD_CATEGORY = "category";
    public static final String FIELD_NAME_KEY = "nameKey";
    public static final String FIELD_ID = "_id";

    public static final Sort SORT = Sort.by(Sort.Order.asc(FIELD_NAME_KEY), Sort.Order.asc(FIELD_ID));

    private ProductQueryFactory() {
    }

    /** Filter shared by the count and the page query. Always restricted to active products. */
    public static Criteria filter(SearchCriteria criteria) {
        Criteria filter = Criteria.where(FIELD_ACTIVE).is(true);
        if (criteria.category() != null) {
            // Stored as the enum name. Use the plain string so the query document can also be
            // passed to a raw `explain` command in tests.
            filter.and(FIELD_CATEGORY).is(criteria.category().name());
        }
        if (criteria.hasPrefix()) {
            Criteria nameKey = filter.and(FIELD_NAME_KEY).gte(criteria.prefix());
            PrefixRange.exclusiveUpperBound(criteria.prefix()).ifPresent(nameKey::lt);
        }
        return filter;
    }

    public static Query countQuery(SearchCriteria criteria) {
        return new Query(filter(criteria));
    }

    public static Query pageQuery(SearchCriteria criteria) {
        Query query = new Query(filter(criteria))
                .with(SORT)
                .skip(criteria.offset())
                .limit(criteria.size());
        // Only fetch the public fields; _id is included by default.
        query.fields().include("name", FIELD_CATEGORY, "priceCents");
        return query;
    }
}
