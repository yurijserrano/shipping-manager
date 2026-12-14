package br.com.yuriserrano.shippingmanager.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record TrackingEvent(UUID shipmentId, ShipmentStatus status, Instant occurredAt) {

    public TrackingEvent {
        Objects.requireNonNull(shipmentId, "shipmentId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
