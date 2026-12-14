package br.com.yuriserrano.shippingmanager.persistence;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;

@Entity
@Table(name = "shipment")
class ShipmentEntity {

    @Id
    private UUID id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quote_id")
    private QuoteEntity quote;
    private String selectedMethod;
    @Column(secondPrecision = 9)
    private Instant createdAt;
    private String status;

    protected ShipmentEntity() {
    }

    ShipmentEntity(Shipment shipment, QuoteEntity quote) {
        this.id = shipment.id();
        this.quote = quote;
        selectedMethod = shipment.selectedOption().method().name();
        createdAt = shipment.createdAt();
        status = shipment.status().name();
    }

    void applyTransition(Shipment successor) {
        if (!snapshot().transitionTo(successor.status()).equals(successor)) {
            throw new IllegalArgumentException("A transition cannot change shipment terms");
        }
        status = successor.status().name();
    }

    Shipment snapshot() {
        var consumed = quote.snapshot(true);
        var selected = consumed.optionFor(ShippingMethod.valueOf(selectedMethod)).orElseThrow();
        return new Shipment(id, consumed, selected, createdAt, ShipmentStatus.valueOf(status));
    }
}
