package com.searchhub.catalog.common.error;

import com.searchhub.catalog.product.search.InvalidSearchRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;

/**
 * Maps errors to RFC 9457 problem details. Extends {@link ResponseEntityExceptionHandler} so that
 * standard Spring MVC errors (404, 405, ...) keep their status instead of being swallowed by the
 * catch-all 500 handler.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(InvalidSearchRequestException.class)
    public ResponseEntity<ProblemDetail> handleInvalidSearch(InvalidSearchRequestException ex) {
        return ResponseEntity.badRequest().body(badRequest(ex.getErrors()));
    }

    /** Non-numeric or out-of-int-range page/size values. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
                                                        HttpStatusCode status, WebRequest request) {
        String field = ex instanceof MethodArgumentTypeMismatchException mismatch
                ? mismatch.getName()
                : String.valueOf(ex.getPropertyName());
        ProblemDetail body = badRequest(List.of(
                new InvalidSearchRequestException.FieldError(field, "must be an integer")));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).headers(headers).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        log.error("Unhandled error while processing request", ex);
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred. Please try again later.");
        body.setTitle("Internal server error");
        return ResponseEntity.internalServerError().body(body);
    }

    private static ProblemDetail badRequest(List<InvalidSearchRequestException.FieldError> errors) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "One or more search parameters are invalid.");
        body.setTitle("Invalid search request");
        body.setProperty("errors", errors);
        return body;
    }
}
