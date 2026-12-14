package br.com.yuriserrano.shippingmanager.domain;

public final class InvalidShipmentTransitionException extends RuntimeException {

    private final ShipmentStatus current;
    private final ShipmentStatus target;

    public InvalidShipmentTransitionException(ShipmentStatus current, ShipmentStatus target) {
        super("Cannot transition shipment from " + current + " to " + target);
        this.current = current;
        this.target = target;
    }

    public ShipmentStatus current() {
        return current;
    }

    public ShipmentStatus target() {
        return target;
    }
}
