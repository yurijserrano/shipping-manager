package br.com.yuriserrano.shippingmanager.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** A shipment snapshot references the quote after consumption, including after cancellation. */
public record Shipment(
        UUID id,
        ShippingQuote quote,
        ShippingOption selectedOption,
        Instant createdAt,
        ShipmentStatus status
) {
    public Shipment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(quote, "quote");
        Objects.requireNonNull(selectedOption, "selectedOption");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(status, "status");

        if (!quote.used()) {
            throw new IllegalArgumentException("A shipment must reference a consumed quote");
        }
        if (!quote.options().contains(selectedOption)) {
            throw new IllegalArgumentException("The selected option must match the original quote terms");
        }
        if (!quote.isWithinValidityPeriod(createdAt)) {
            throw new IllegalArgumentException("Shipment creation must fall within the quote validity period");
        }
    }

    public List<ShipmentStatus> allowedTransitions() {
        return status.allowedTransitions();
    }

    public Shipment transitionTo(ShipmentStatus target) {
        return status.transition(this, target);
    }

    public TrackingEvent initialTrackingEvent() {
        return new TrackingEvent(id, ShipmentStatus.CREATED, createdAt);
    }
}
