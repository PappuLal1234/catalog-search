package com.searchhub.catalog.product.domain;

import java.util.Arrays;
import java.util.Optional;

public enum Category {
    TOOLS, OFFICE, ELECTRONICS;

    /** Exact, case-sensitive match on the enum name (the API contract forbids case folding). */
    public static Optional<Category> fromExactName(String value) {
        return Arrays.stream(values()).filter(c -> c.name().equals(value)).findFirst();
    }
}
