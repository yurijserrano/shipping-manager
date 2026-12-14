package br.com.yuriserrano.shippingmanager.persistence;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

@Entity
@Immutable
@Table(name = "tracking_event")
class TrackingEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long eventOrder;
    private UUID shipmentId;
    private String status;
    @Column(secondPrecision = 9)
    private Instant occurredAt;

    protected TrackingEntity() {
    }

    TrackingEntity(TrackingEvent event) {
        shipmentId = event.shipmentId();
        status = event.status().name();
        occurredAt = event.occurredAt();
    }

    TrackingEvent snapshot() {
        return new TrackingEvent(shipmentId, ShipmentStatus.valueOf(status), occurredAt);
    }
}
