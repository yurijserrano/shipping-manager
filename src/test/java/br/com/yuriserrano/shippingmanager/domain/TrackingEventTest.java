package br.com.yuriserrano.shippingmanager.domain;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.CREATED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class TrackingEventTest {
    private static final UUID SHIPMENT_ID = UUID.fromString("96a5792f-b684-40f0-aeca-c7a0cbd3de61");
    private static final Instant TIME = Instant.parse("2026-12-14T12:00:00.125Z");

    @Test
    void supportsExactlyTheApprovedShipmentStatuses() {
        assertThat(ShipmentStatus.values()).extracting(Enum::name).containsExactlyInAnyOrder(
                "CREATED", "DISPATCHED", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED");
    }

    @ParameterizedTest
    @EnumSource(ShipmentStatus.class)
    void recordsOccurrenceForTheSpecifiedShipment(ShipmentStatus status) {
        var event = new TrackingEvent(SHIPMENT_ID, status, TIME);
        assertThat(event.shipmentId()).isEqualTo(SHIPMENT_ID);
        assertThat(event.status()).isEqualTo(status);
        assertThat(event.occurredAt()).isEqualTo(TIME);
        assertThat(event).isNotEqualTo(new TrackingEvent(SHIPMENT_ID, status, TIME.plusNanos(1)));
    }

    @Test
    void rejectsIncompleteEvents() {
        assertThatNullPointerException().isThrownBy(() -> new TrackingEvent(null, CREATED, TIME));
        assertThatNullPointerException().isThrownBy(() -> new TrackingEvent(SHIPMENT_ID, null, TIME));
        assertThatNullPointerException().isThrownBy(() -> new TrackingEvent(SHIPMENT_ID, CREATED, null));
    }
}
