package br.com.yuriserrano.shippingmanager.persistence;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.yuriserrano.shippingmanager.application.QuoteRegistration;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.InvalidShipmentTransitionException;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.*;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.*;
import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.parcel;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ShipmentLifecycleTest extends LifecycleFixtures {

    private static final PostalCode ORIGIN = new PostalCode("01001000");
    private static final PostalCode DESTINATION = new PostalCode("13010000");
    private static final ShippingOption TERMS = new ShippingOption(ShippingMethod.STANDARD, new BigDecimal("27.50"), 3);

    @Autowired
    private QuoteRegistration registration;

    @Test
    void deliversTheContractedShipmentAndRejectsCancellationAfterEveryStep() {
        var original = registerAndShip();
        var expected = new ArrayList<>(List.of(original.initialTrackingEvent()));
        for (var target : List.of(DISPATCHED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED)) {
            now.updateAndGet(instant -> instant.plusNanos(1));
            var updated = service.transition(original.id(), target);
            expected.add(new TrackingEvent(original.id(), target, now.get()));

            assertThat(updated).isEqualTo(new Shipment(original.id(), original.quote(), TERMS,
                    original.createdAt(), target));
            assertThatExceptionOfType(InvalidShipmentTransitionException.class)
                    .isThrownBy(() -> service.transition(original.id(), CANCELLED));
            assertSnapshot(updated, expected);
        }
        assertLookups(1);
    }

    @Test
    void cancelsExactlyOnceAndKeepsEqualTimeEventsSeparateFromAnotherShipment() {
        var original = registerAndShip();
        var other = registerAndShip();

        var cancelled = service.transition(original.id(), CANCELLED);
        assertThat(cancelled).isEqualTo(new Shipment(original.id(), original.quote(), TERMS,
                original.createdAt(), CANCELLED));
        assertThatExceptionOfType(InvalidShipmentTransitionException.class)
                .isThrownBy(() -> service.transition(original.id(), CANCELLED));
        assertThatExceptionOfType(InvalidShipmentTransitionException.class)
                .isThrownBy(() -> service.transition(original.id(), DISPATCHED));
        assertFailure(() -> service.create(original.quote().id(), ShippingMethod.STANDARD), QUOTE_ALREADY_USED);
        assertSnapshot(cancelled, List.of(original.initialTrackingEvent(),
                new TrackingEvent(original.id(), CANCELLED, original.createdAt())));
        assertSnapshot(other, List.of(other.initialTrackingEvent()));
        assertLookups(2);
    }

    @Test
    void distinguishesInvalidUnknownAndExistingIdsWithNoHistory() {
        assertFailure(() -> service.history(null), INVALID_INPUT);
        assertFailure(() -> service.history(UUID.randomUUID()), SHIPMENT_NOT_FOUND);
        var quote = PersistenceFixtures.quote();
        quotes.insert(quote);
        var shipment = new Shipment(UUID.randomUUID(), quote.asConsumed(), PersistenceFixtures.STANDARD,
                now.get(), CREATED);
        shipments.insert(shipment);
        assertThat(service.history(shipment.id())).isEmpty();
    }

    private Shipment registerAndShip() {
        when(provider.lookup(ORIGIN)).thenReturn(
                new PostalCodeLocation(ORIGIN, "São Paulo", BrazilianState.SP, "3550308"));
        when(provider.lookup(DESTINATION)).thenReturn(
                new PostalCodeLocation(DESTINATION, "Campinas", BrazilianState.SP, "3509502"));
        var quote = registration.register(ORIGIN, DESTINATION, parcel("2.4000000000000000001", "10", "10", "10"));
        assertThat(quote.used()).isFalse();
        assertThat(quote.chargeableWeightKg()).isEqualByComparingTo("2.5");
        assertThat(quote.optionFor(ShippingMethod.STANDARD)).contains(TERMS);

        var shipment = service.create(quote.id(), ShippingMethod.STANDARD);
        assertThat(shipment.status()).isEqualTo(CREATED);
        assertThat(shipment.selectedOption()).isEqualTo(TERMS);
        assertThat(shipment.quote()).isEqualTo(quote.asConsumed());
        assertSnapshot(shipment, List.of(new TrackingEvent(shipment.id(), CREATED, now.get())));
        return shipment;
    }

    private void assertSnapshot(Shipment shipment, List<TrackingEvent> expected) {
        assertThat(shipments.findById(shipment.id())).contains(shipment);
        var quote = registration.findById(shipment.quote().id()).orElseThrow();
        assertThat(quote).isEqualTo(shipment.quote());
        assertThat(quote.used()).isTrue();
        var history = service.history(shipment.id());
        assertThat(history).isEqualTo(expected);
        assertThat(history.getLast().status()).isEqualTo(shipment.status());
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(history::clear);
    }

    private void assertLookups(int count) {
        verify(provider, times(count)).lookup(ORIGIN);
        verify(provider, times(count)).lookup(DESTINATION);
        verifyNoMoreInteractions(provider);
    }
}
