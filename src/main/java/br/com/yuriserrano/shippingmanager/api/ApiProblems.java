package br.com.yuriserrano.shippingmanager.api;

import java.net.URI;
import java.util.Collections;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiProblems {

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handle(Exception failure, HttpServletRequest request) {
        Problem problem = classify(failure);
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
        body.setInstance(URI.create(request.getRequestURI()));
        return response.contentType(MediaType.APPLICATION_PROBLEM_JSON).body(body);
    }

    private static boolean acceptsProblem(HttpServletRequest request) {
        var values = Collections.list(request.getHeaders(HttpHeaders.ACCEPT));
        try {
            return values.isEmpty() || MediaType.parseMediaTypes(values).stream()
                    .filter(type -> type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .max(java.util.Comparator.comparingInt(type ->
                            type.isWildcardType() ? 0 : type.isWildcardSubtype() ? 1 : 2))
                    .filter(type -> type.getQualityValue() > 0).isPresent();
        } catch (InvalidMediaTypeException invalid) {
            return false;
        }
    }

    private static Problem classify(Exception failure) {
        if (failure instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            var status = HttpStatus.valueOf(error.getStatusCode().value());
            return new Problem(status, status.name(), status.getReasonPhrase());
        }
        return new Problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "The operation could not be completed.");
    }

    private record Problem(HttpStatus status, String code, String detail) {
    }
}
