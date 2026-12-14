package br.com.yuriserrano.shippingmanager.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;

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
}
