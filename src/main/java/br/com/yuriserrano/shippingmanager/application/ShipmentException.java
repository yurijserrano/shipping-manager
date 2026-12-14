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
        CLOCK_REGRESSION
    }

    private final Reason reason;

    public ShipmentException(Reason reason) {
        super("Shipment operation failed: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
