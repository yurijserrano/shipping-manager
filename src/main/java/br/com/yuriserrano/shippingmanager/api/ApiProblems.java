package br.com.yuriserrano.shippingmanager.api;

import java.net.URI;
import java.util.Collections;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;
import br.com.yuriserrano.shippingmanager.application.ShipmentException;
import br.com.yuriserrano.shippingmanager.domain.InvalidShipmentTransitionException;

@RestControllerAdvice
class ApiProblems {

    private static final Logger LOG = LoggerFactory.getLogger(ApiProblems.class);

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handle(Exception failure, HttpServletRequest request) {
        Problem problem = classify(failure);
        if (problem.status() == HttpStatus.INTERNAL_SERVER_ERROR) {
            logInternalError(failure);
        }
        var response = ResponseEntity.status(problem.status());
        if (failure instanceof ErrorResponse error) {
            response.headers(error.getHeaders());
        }
        if (!acceptsProblem(request)) {
            return response.build();
        }

        ProblemDetail body = ProblemDetail.forStatusAndDetail(problem.status(), problem.detail());
        body.setType(URI.create("urn:shipping-manager:problem:" + problem.code()));
        body.setProperty("code", problem.code());
        var errors = fieldErrors(failure);
        if (!errors.isEmpty()) {
            body.setProperty("errors", errors);
        }
        body.setInstance(URI.create(request.getRequestURI()));
        return response.contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    private static void logInternalError(Exception failure) {
        // Exception messages, including nested ones, may contain SQL or request values.
        String kind = failure instanceof ShipmentException shipment
                ? shipment.reason().name() : failure.getClass().getName();
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(failure);
        var trace = cause.getStackTrace();
        LOG.error("Unexpected API failure [{}], cause {} at {}", kind, cause.getClass().getName(),
                trace.length == 0 ? "unknown location" : trace[0]);
    }

    private record FieldIssue(String field, String reason) {
    }

    // Iterate a fixed public vocabulary, never serialize binding paths, rejected values or validator messages.
    private static final List<String> FIELDS = List.of("actualWeightKg", "destination", "heightCm", "lengthCm",
            "method", "origin", "quoteId", "status", "widthCm");

    private static List<FieldIssue> fieldErrors(Exception failure) {
        if (failure instanceof MethodArgumentNotValidException invalid
                && invalid.getBindingResult().getTarget() instanceof ApiRequest) {
            return FIELDS.stream().filter(field -> invalid.getBindingResult().getFieldErrors(field).stream()
                            .anyMatch(error -> "NotNull".equals(error.getCode())))
                    .limit(6).map(field -> new FieldIssue(field, "required")).toList();
        }
        if (failure instanceof ApiRequest.InvalidInput invalid && invalid.field != null && FIELDS.contains(invalid.field)) {
            return List.of(new FieldIssue(invalid.field, "invalid"));
        }
        return List.of();
    }

    private static boolean acceptsProblem(HttpServletRequest request) {
        var values = Collections.list(request.getHeaders(HttpHeaders.ACCEPT));
        try {
            return values.isEmpty() || ApiNegotiation.quality(MediaType.parseMediaTypes(values),
                    MediaType.APPLICATION_PROBLEM_JSON) > 0;
        } catch (InvalidMediaTypeException invalid) {
            return false;
        }
    }

    private static Problem classify(Exception failure) {
        if (failure instanceof InvalidShipmentTransitionException) {
            return new Problem(HttpStatus.CONFLICT, "INVALID_TRANSITION", "Transition unavailable in the current state.");
        }
        if (failure instanceof PostalCodeLookupException lookup) {
            String code = "POSTAL_CODE_" + lookup.reason().name();
            return switch (lookup.reason()) {
                case NOT_FOUND -> new Problem(HttpStatus.UNPROCESSABLE_CONTENT, code, "Postal code not found.");
                case UNAVAILABLE, CONNECTION_FAILED, CONNECTION_TIMEOUT, RESPONSE_TIMEOUT ->
                        new Problem(HttpStatus.SERVICE_UNAVAILABLE, code, "Postal code service unavailable.");
                case UNEXPECTED_RESPONSE, EMPTY_RESPONSE, MALFORMED_RESPONSE, INVALID_LOCATION ->
                        new Problem(HttpStatus.BAD_GATEWAY, code, "Invalid postal code service response.");
            };
        }
        if (failure instanceof ShipmentException shipment) {
            String code = shipment.reason().name();
            return switch (shipment.reason()) {
                case QUOTE_NOT_FOUND -> new Problem(HttpStatus.NOT_FOUND, code, "Quote not found.");
                case SHIPMENT_NOT_FOUND -> new Problem(HttpStatus.NOT_FOUND, code, "Shipment not found.");
                case QUOTE_EXPIRED -> new Problem(HttpStatus.CONFLICT, code, "Quote has expired.");
                case QUOTE_ALREADY_USED -> new Problem(HttpStatus.CONFLICT, code, "Quote has already been used.");
                case METHOD_UNAVAILABLE -> new Problem(HttpStatus.UNPROCESSABLE_CONTENT, code,
                        "Method unavailable for this quote.");
                case INVALID_INPUT -> new Problem(HttpStatus.BAD_REQUEST, code, "Invalid shipment request.");
                case LOCK_TIMEOUT -> new Problem(HttpStatus.SERVICE_UNAVAILABLE, code,
                        "Temporary contention prevented the operation.");
                case CLOCK_REGRESSION, INCONSISTENT_HISTORY -> internalError();
            };
        }
        if (failure instanceof HttpMessageNotReadableException) {
            return new Problem(HttpStatus.BAD_REQUEST, "INVALID_BODY", "Expected a valid JSON request object.");
        }
        if (failure instanceof ResponseStatusException status
                && status.getStatusCode().value() == 400) {
            return new Problem(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Invalid request value.");
        }
        if (failure instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            var status = HttpStatus.valueOf(error.getStatusCode().value());
            return new Problem(status, status.name(), status.getReasonPhrase());
        }
        return internalError();
    }

    private static Problem internalError() {
        return new Problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "The operation could not be completed.");
    }

    private record Problem(HttpStatus status, String code, String detail) {
    }
}
