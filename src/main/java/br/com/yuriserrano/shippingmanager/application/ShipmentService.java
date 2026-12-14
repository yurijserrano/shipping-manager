package br.com.yuriserrano.shippingmanager.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.*;

@Service
public class ShipmentService {

    private final QuoteRepository quotes;
    private final ShipmentRepository shipments;
    private final TrackingRepository tracking;
    private final Clock clock;

    public ShipmentService(QuoteRepository quotes, ShipmentRepository shipments, TrackingRepository tracking,
                           Clock clock) {
        this.quotes = quotes;
        this.shipments = shipments;
        this.tracking = tracking;
        this.clock = clock;
    }

    @Transactional
    public Shipment create(UUID quoteId, ShippingMethod method) {
        if (quoteId == null || method == null) {
            throw new ShipmentException(INVALID_INPUT);
        }
        var quote = quotes.lockForShipment(quoteId).orElseThrow(() -> new ShipmentException(QUOTE_NOT_FOUND));
        Instant now = clock.instant();
        if (quote.used()) {
            throw new ShipmentException(QUOTE_ALREADY_USED);
        }
        if (!quote.canCreateShipmentAt(now)) {
            throw new ShipmentException(quote.isExpiredAt(now) ? QUOTE_EXPIRED : CLOCK_REGRESSION);
        }
        var option = quote.optionFor(method).orElseThrow(() -> new ShipmentException(METHOD_UNAVAILABLE));
        var shipment = new Shipment(UUID.randomUUID(), quote.asConsumed(), option, now, ShipmentStatus.CREATED);
        shipments.insert(shipment);
        tracking.append(shipment.initialTrackingEvent());
        return shipment;
    }

    @Transactional
    public Shipment transition(UUID shipmentId, ShipmentStatus target) {
        if (shipmentId == null || target == null) {
            throw new ShipmentException(INVALID_INPUT);
        }
        var current = shipments.lockForTransition(shipmentId)
                .orElseThrow(() -> new ShipmentException(SHIPMENT_NOT_FOUND));
        var successor = current.transitionTo(target);
        var history = tracking.history(shipmentId);
        if (history.isEmpty() || history.getLast().status() != current.status()
                || history.getLast().occurredAt().isBefore(current.createdAt())) {
            throw new ShipmentException(INCONSISTENT_HISTORY);
        }
        Instant now = clock.instant();
        if (now.isBefore(history.getLast().occurredAt())) {
            throw new ShipmentException(CLOCK_REGRESSION);
        }
        shipments.applyTransition(successor);
        tracking.append(new TrackingEvent(shipmentId, target, now));
        return successor;
    }

    @Transactional(readOnly = true)
    public List<TrackingEvent> history(UUID shipmentId) {
        if (shipmentId == null) {
            throw new ShipmentException(INVALID_INPUT);
        }
        if (!shipments.existsById(shipmentId)) {
            throw new ShipmentException(SHIPMENT_NOT_FOUND);
        }
        return tracking.history(shipmentId);
    }
}
