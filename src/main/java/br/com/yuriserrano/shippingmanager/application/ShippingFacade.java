package br.com.yuriserrano.shippingmanager.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.QUOTE_NOT_FOUND;
import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.SHIPMENT_NOT_FOUND;

/** Application entry point for the catalog, quote registration and shipment lifecycle. */
@Component
public class ShippingFacade {

    private final QuoteRegistration registration;
    private final ShipmentService lifecycle;
    private final ShipmentRepository shipments;

    public ShippingFacade(QuoteRegistration registration, ShipmentService lifecycle, ShipmentRepository shipments) {
        this.registration = registration;
        this.lifecycle = lifecycle;
        this.shipments = shipments;
    }

    public List<ShippingMethod> methods() {
        return List.of(ShippingMethod.values());
    }

    public ShippingQuote register(PostalCode origin, PostalCode destination, ShippingPackage parcel) {
        return registration.register(origin, destination, parcel);
    }

    public ShippingQuote quote(UUID id) {
        return registration.findById(id).orElseThrow(() -> new ShipmentException(QUOTE_NOT_FOUND));
    }

    public Shipment create(UUID quoteId, ShippingMethod method) {
        return lifecycle.create(quoteId, method);
    }

    public Shipment shipment(UUID id) {
        return shipments.findById(id).orElseThrow(() -> new ShipmentException(SHIPMENT_NOT_FOUND));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ShipmentPage shipments(Optional<ShipmentStatus> status, int page, int size) {
        return new ShipmentPage(shipments.list(status, page, size), shipments.count(status));
    }

    public Shipment transition(UUID id, ShipmentStatus status) {
        return lifecycle.transition(id, status);
    }

    public List<TrackingEvent> history(UUID id) {
        return lifecycle.history(id);
    }

    public record ShipmentPage(List<Shipment> items, long total) {
        public ShipmentPage {
            items = List.copyOf(items);
        }
    }
}
