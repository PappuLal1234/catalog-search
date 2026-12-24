package com.searchhub.catalog.product.search;

import java.util.List;

/** Raised when search parameters violate the API contract; mapped to HTTP 400. */
public class InvalidSearchRequestException extends RuntimeException {

    public record FieldError(String field, String message) { }

    private final List<FieldError> errors;

    public InvalidSearchRequestException(List<FieldError> errors) {
        super("Invalid search request: " + errors);
        this.errors = List.copyOf(errors);
    }

    public List<FieldError> getErrors() {
        return errors;
    }
}
