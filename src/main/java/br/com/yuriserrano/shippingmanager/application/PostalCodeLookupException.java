package br.com.yuriserrano.shippingmanager.application;

import java.util.Objects;

public final class PostalCodeLookupException extends RuntimeException {
    public enum Reason {
        NOT_FOUND,
        UNAVAILABLE,
        CONNECTION_FAILED,
        CONNECTION_TIMEOUT,
        RESPONSE_TIMEOUT,
        UNEXPECTED_RESPONSE,
        EMPTY_RESPONSE,
        MALFORMED_RESPONSE,
        INVALID_LOCATION
    }

    private final Reason reason;

    public PostalCodeLookupException(Reason reason) {
        this(reason, null);
    }

    public PostalCodeLookupException(Reason reason, Throwable cause) {
        super("Postal code lookup failed: " + Objects.requireNonNull(reason, "reason"), cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
