package br.com.yuriserrano.shippingmanager.persistence;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.yuriserrano.shippingmanager.application.QuoteRepository;
import br.com.yuriserrano.shippingmanager.application.ShipmentRepository;
import br.com.yuriserrano.shippingmanager.application.TrackingRepository;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@SpringBootTest
class TrackingPersistenceTest {

    @Autowired
    private QuoteRepository quotes;
    @Autowired
    private ShipmentRepository shipments;
    @Autowired
    private TrackingRepository tracking;

    @ParameterizedTest
    @EnumSource(ShipmentStatus.class)
    void retainsTheRecordedStatusAndInstant(ShipmentStatus status) {
        var shipment = shipment(status);
        var event = new TrackingEvent(shipment.id(), status, CREATED.plusNanos(7));
        tracking.append(event);

        assertThat(tracking.history(shipment.id())).containsExactly(event);
    }

    @Test
    void ordersByInstantThenInsertionAndKeepsHistoriesSeparate() {
        var first = shipment(ShipmentStatus.DELIVERED);
        var second = shipment(ShipmentStatus.CREATED);
        var dispatched = new TrackingEvent(first.id(), ShipmentStatus.DISPATCHED, CREATED.plusNanos(1));
        var transit = new TrackingEvent(first.id(), ShipmentStatus.IN_TRANSIT, CREATED.plusNanos(1));
        var out = new TrackingEvent(first.id(), ShipmentStatus.OUT_FOR_DELIVERY, CREATED.plusNanos(1));
        var delivered = new TrackingEvent(first.id(), ShipmentStatus.DELIVERED, CREATED.plusNanos(1));
        assertThat(tracking.history(first.id())).isEmpty();

        tracking.append(dispatched);
        tracking.append(second.initialTrackingEvent());
        tracking.append(transit);
        tracking.append(out);
        tracking.append(delivered);
        tracking.append(first.initialTrackingEvent());

        var history = tracking.history(first.id());
        assertThat(history).containsExactly(first.initialTrackingEvent(), dispatched, transit, out, delivered);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(history::clear);
        assertThat(tracking.history(second.id())).containsExactly(second.initialTrackingEvent());
        assertThat(tracking.history(UUID.randomUUID())).isEmpty();
    }

    @Test
    void rejectsOrphansInvalidStatusesAndRemovalOfAReferencedShipment(@Autowired JdbcTemplate jdbc) {
        var shipment = shipment(ShipmentStatus.CREATED);
        tracking.append(shipment.initialTrackingEvent());
        String insert = "insert into tracking_event (shipment_id, status, occurred_at) values (?, ?, ?)";
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(insert, UUID.randomUUID(), "CREATED", CREATED));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(insert, shipment.id(), "UNKNOWN", CREATED));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(insert, shipment.id(), "DISPATCHED", null));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("delete from shipment where id = ?", shipment.id()));
        assertThat(tracking.history(shipment.id())).containsExactly(shipment.initialTrackingEvent());
    }

    @Test
    void rollsBackEarlierAppendsOnDuplicateSnapshot(@Autowired TransactionTemplate transaction) {
        var shipment = shipment(ShipmentStatus.CREATED);
        var event = shipment.initialTrackingEvent();
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                transaction.executeWithoutResult(status -> {
                    tracking.append(event);
                    tracking.append(event);
                }));
        assertThat(tracking.history(shipment.id())).isEmpty();
    }

    private Shipment shipment(ShipmentStatus status) {
        var quote = quote();
        quotes.insert(quote);
        var shipment = new Shipment(UUID.randomUUID(), consumed(quote), STANDARD, CREATED, status);
        shipments.insert(shipment);
        return shipment;
    }
}
