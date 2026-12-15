package br.com.yuriserrano.shippingmanager.application;

public final class ShipmentException extends RuntimeException {

    public enum Reason {
        INVALID_INPUT,
        QUOTE_NOT_FOUND,
        QUOTE_EXPIRED,
        QUOTE_ALREADY_USED,
        METHOD_UNAVAILABLE,
        SHIPMENT_NOT_FOUND,
        INCONSISTENT_HISTORY,
        LOCK_TIMEOUT,
        CLOCK_REGRESSION
    }

    private final Reason reason;

    public ShipmentException(Reason reason) {
        this(reason, null);
    }

    public ShipmentException(Reason reason, Throwable cause) {
        super("Shipment operation failed: " + reason, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
