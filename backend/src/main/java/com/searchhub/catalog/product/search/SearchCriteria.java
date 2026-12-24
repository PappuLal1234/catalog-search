package com.searchhub.catalog.product.search;

import com.searchhub.catalog.product.domain.Category;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Validated, normalized search input. The only way to build one from raw request values is
 * {@link #from}, so anything downstream can trust the invariants below.
 *
 * @param prefix   trimmed, lower-cased (Locale.ROOT) literal prefix; empty means "match all"
 * @param category exact category filter, or {@code null} for all categories
 * @param page     zero-based page, 0..{@value #MAX_PAGE}
 * @param size     page size, {@value #MIN_SIZE}..{@value #MAX_SIZE}
 */
public record SearchCriteria(String prefix, Category category, int page, int size) {

    public static final int MAX_QUERY_LENGTH = 80;
    public static final int DEFAULT_PAGE = 0;
    public static final int MAX_PAGE = 1000;
    public static final int DEFAULT_SIZE = 20;
    public static final int MIN_SIZE = 1;
    public static final int MAX_SIZE = 100;

    public SearchCriteria {
        if (prefix == null) {
            throw new IllegalArgumentException("prefix must not be null (use empty string)");
        }
    }

    public static SearchCriteria from(String rawQuery, String rawCategory, Integer rawPage, Integer rawSize) {
        List<InvalidSearchRequestException.FieldError> errors = new ArrayList<>();

        String trimmedQuery = rawQuery == null ? "" : rawQuery.trim();
        if (trimmedQuery.length() > MAX_QUERY_LENGTH) {
            errors.add(new InvalidSearchRequestException.FieldError(
                    "q", "must be at most " + MAX_QUERY_LENGTH + " characters after trimming"));
        }

        Category category = null;
        String trimmedCategory = rawCategory == null ? "" : rawCategory.trim();
        if (!trimmedCategory.isEmpty()) {
            Optional<Category> parsed = Category.fromExactName(trimmedCategory);
            if (parsed.isEmpty()) {
                errors.add(new InvalidSearchRequestException.FieldError(
                        "category", "must be one of TOOLS, OFFICE, ELECTRONICS"));
            } else {
                category = parsed.get();
            }
        }

        int page = rawPage == null ? DEFAULT_PAGE : rawPage;
        if (page < 0 || page > MAX_PAGE) {
            errors.add(new InvalidSearchRequestException.FieldError(
                    "page", "must be between 0 and " + MAX_PAGE));
        }

        int size = rawSize == null ? DEFAULT_SIZE : rawSize;
        if (size < MIN_SIZE || size > MAX_SIZE) {
            errors.add(new InvalidSearchRequestException.FieldError(
                    "size", "must be between " + MIN_SIZE + " and " + MAX_SIZE));
        }

        if (!errors.isEmpty()) {
            throw new InvalidSearchRequestException(errors);
        }
        return new SearchCriteria(trimmedQuery.toLowerCase(Locale.ROOT), category, page, size);
    }

    public boolean hasPrefix() {
        return !prefix.isEmpty();
    }

    /** Documents to skip. At most 1000 * 100 = 100,000, so it always fits in an int. */
    public int offset() {
        return page * size;
    }
}
