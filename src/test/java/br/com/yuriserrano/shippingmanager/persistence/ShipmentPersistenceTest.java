package br.com.yuriserrano.shippingmanager.persistence;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import br.com.yuriserrano.shippingmanager.application.QuoteRepository;
import br.com.yuriserrano.shippingmanager.application.ShipmentRepository;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;

import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@SpringBootTest
class ShipmentPersistenceTest {

    @Autowired
    private QuoteRepository quotes;
    @Autowired
    private ShipmentRepository shipments;
    @Autowired
    private JdbcTemplate jdbc;

    @ParameterizedTest
    @EnumSource(ShipmentStatus.class)
    void readsStoredTermsAndDerivesUsageEvenAfterCancellation(ShipmentStatus status) {
        var shipment = insert(UUID.randomUUID(), status, 1);

        assertThat(shipments.findById(shipment.id())).contains(shipment);
        assertThat(quotes.findById(shipment.quote().id())).contains(shipment.quote());
        assertThat(shipments.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.BEFORE_METHOD)
    void pagesCompleteSnapshotsInStableOrderWithOptionalStatusFiltering() {
        var a = insert(new UUID(0, 1), ShipmentStatus.CREATED, 1);
        var b = insert(new UUID(0, 2), ShipmentStatus.CREATED, 1);
        var newer = insert(new UUID(0, 3), ShipmentStatus.CANCELLED, 2);

        assertThat(shipments.list(Optional.empty(), 0, 2)).containsExactly(newer, a);
        assertThat(shipments.list(Optional.empty(), 1, 2)).containsExactly(b);
        assertThat(shipments.list(Optional.of(ShipmentStatus.CREATED), 0, 2)).containsExactly(a, b);
        assertThat(shipments.list(Optional.of(ShipmentStatus.DISPATCHED), 0, 2)).isEmpty();
    }

    @Test
    void rejectsARepricedSnapshotEvenWhenTheMethodExists() {
        var original = quote();
        quotes.insert(original);
        var changed = new ShippingOption(ShippingMethod.STANDARD, new BigDecimal("10.00"), 1);
        var altered = new ShippingQuote(original.id(), original.origin(), original.destination(), original.zone(),
                original.shippingPackage(), List.of(ECONOMY, changed, EXPRESS), CREATED, true);
        var shipment = new Shipment(UUID.randomUUID(), altered, changed, CREATED, ShipmentStatus.CREATED);

        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> shipments.insert(shipment));
        assertThat(shipments.findById(shipment.id())).isEmpty();
        assertThat(quotes.findById(original.id())).contains(original);
    }

    @Test
    void databaseRejectsReuseDuplicateIdentityAndInvalidReferences() {
        var original = insert(UUID.randomUUID(), ShipmentStatus.CANCELLED, 0);
        var other = quote(PARCEL, List.of(ECONOMY));
        quotes.insert(other);
        String sql = """
                insert into shipment (id, quote_id, selected_method, created_at, status)
                values (?, ?, ?, ?, ?)
                """;
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(sql, UUID.randomUUID(), original.quote().id(), "ECONOMY", CREATED, "CREATED"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(sql, original.id(), other.id(), "ECONOMY", CREATED, "CREATED"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(sql, UUID.randomUUID(), UUID.randomUUID(), "ECONOMY", CREATED, "CREATED"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(sql, UUID.randomUUID(), other.id(), "STANDARD", CREATED, "CREATED"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update(sql, UUID.randomUUID(), other.id(), "ECONOMY", CREATED, "UNKNOWN"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("delete from shipping_option where quote_id = ? and method = 'STANDARD'",
                        original.quote().id()));
        assertThat(shipments.findById(original.id())).contains(original);
        assertThat(quotes.findById(other.id())).contains(other);
    }

    private Shipment insert(UUID id, ShipmentStatus status, long nanos) {
        var quote = quote();
        quotes.insert(quote);
        var shipment = new Shipment(id, consumed(quote), STANDARD, CREATED.plusNanos(nanos), status);
        shipments.insert(shipment);
        return shipment;
    }
}
