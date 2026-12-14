package br.com.yuriserrano.shippingmanager.persistence;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;

import br.com.yuriserrano.shippingmanager.application.ShipmentException;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.*;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.STANDARD;
import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.CREATED;
import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.PARCEL;
import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.consumed;
import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.quote;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;

class ShipmentCreationTest extends LifecycleFixtures {

    @ParameterizedTest
    @EnumSource(ShippingMethod.class)
    void createsAtTheLastValidNanosecondUsingOnlyHistoricalTerms(ShippingMethod method) {
        var original = quote();
        quotes.insert(original);
        now.set(original.expiresAt().minusNanos(1));

        var shipment = service.create(original.id(), method);

        assertThat(shipment.quote()).isEqualTo(consumed(original));
        assertThat(shipment.selectedOption()).isEqualTo(original.optionFor(method).orElseThrow());
        assertThat(shipment.createdAt()).isEqualTo(now.get());
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(shipments.findById(shipment.id())).contains(shipment);
        assertThat(quotes.findById(original.id())).contains(consumed(original));
        assertThat(tracking.history(shipment.id())).containsExactly(
                new TrackingEvent(shipment.id(), ShipmentStatus.CREATED, now.get()));
        assertFailure(() -> service.create(original.id(), method), QUOTE_ALREADY_USED);
        verifyNoInteractions(provider);
    }

    @Test
    void assignsIndependentIdsAtTheSameInstant() {
        var a = quote();
        var b = quote();
        quotes.insert(a);
        quotes.insert(b);
        now.set(CREATED);
        assertThat(service.create(a.id(), STANDARD).id()).isNotEqualTo(service.create(b.id(), STANDARD).id());
    }

    @Test
    void rejectsMissingInputsUnknownQuotesAndAnAbsentHistoricalOption() {
        var quote = quote(PARCEL, List.of(PersistenceFixtures.ECONOMY));
        quotes.insert(quote);
        assertFailure(() -> service.create(null, STANDARD), INVALID_INPUT);
        assertFailure(() -> service.create(quote.id(), null), INVALID_INPUT);
        assertFailure(() -> service.create(UUID.randomUUID(), STANDARD), QUOTE_NOT_FOUND);
        assertFailure(() -> service.create(quote.id(), STANDARD), METHOD_UNAVAILABLE);
        assertNoShipment(quote.id());
        assertThat(quotes.findById(quote.id())).contains(quote);
    }

    @Test
    void rejectsTimesOutsideTheHalfOpenIntervalWithoutConsumingTheQuote() {
        var quote = quote();
        quotes.insert(quote);
        now.set(CREATED.minusNanos(1));
        assertFailure(() -> service.create(quote.id(), STANDARD), CLOCK_REGRESSION);
        now.set(quote.expiresAt());
        assertFailure(() -> service.create(quote.id(), STANDARD), QUOTE_EXPIRED);
        now.set(quote.expiresAt().plusNanos(1));
        assertFailure(() -> service.create(quote.id(), STANDARD), QUOTE_EXPIRED);
        assertNoShipment(quote.id());
        assertThat(quotes.findById(quote.id())).contains(quote);
    }

    @Test
    void initialEventFailureRollsBackTheFlushedShipmentAndConsumption() {
        var quote = quote();
        quotes.insert(quote);
        failEventAfterFlushedStatus(ShipmentStatus.CREATED);

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> service.create(quote.id(), STANDARD));

        assertNoShipment(quote.id());
        assertThat(quotes.findById(quote.id()).orElseThrow().canCreateShipmentAt(now.get())).isTrue();
    }

    @Test
    void oneOfThreeDifferentMethodsWinsAndOnlyItsInitialEventCommits() throws Exception {
        var quote = quote();
        quotes.insert(quote);
        var attempts = transaction.execute(status -> {
            quotes.lockForShipment(quote.id()).orElseThrow();
            var futures = List.of(
                    workers.submit(() -> service.create(quote.id(), ShippingMethod.ECONOMY)),
                    workers.submit(() -> service.create(quote.id(), STANDARD)),
                    workers.submit(() -> service.create(quote.id(), ShippingMethod.EXPRESS)));
            awaitWaiters(3);
            return futures;
        });

        int conflicts = 0;
        Shipment winner = null;
        for (var attempt : attempts) {
            try {
                winner = attempt.get(20, TimeUnit.SECONDS);
            } catch (ExecutionException error) {
                assertThat(error.getCause()).isInstanceOfSatisfying(ShipmentException.class,
                        failure -> assertThat(failure.reason()).isEqualTo(QUOTE_ALREADY_USED));
                conflicts++;
            }
        }
        assertThat(conflicts).isEqualTo(2);
        assertThat(winner).isNotNull();
        assertOnlyWinner(quote, winner);
    }

    @Test
    void reevaluatesTimeAfterWaitingForTheQuoteLock() {
        var quote = quote();
        quotes.insert(quote);
        now.set(quote.expiresAt().minusNanos(1));
        var waiting = transaction.execute(status -> {
            quotes.lockForShipment(quote.id()).orElseThrow();
            var attempt = workers.submit(() -> service.create(quote.id(), STANDARD));
            awaitWaiters(1);
            now.set(quote.expiresAt());
            return attempt;
        });
        assertCompetingFailure(waiting, QUOTE_EXPIRED);
        assertNoShipment(quote.id());
        assertThat(quotes.findById(quote.id())).contains(quote);
    }

    @Test
    void uniqueConstraintStopsACompetingWriterThatBypassesTheServiceLock() {
        var quote = quote();
        quotes.insert(quote);
        var competing = new Shipment(UUID.randomUUID(), consumed(quote), PersistenceFixtures.EXPRESS,
                now.get(), ShipmentStatus.CREATED);
        var loser = transaction.execute(status -> {
            service.create(quote.id(), STANDARD);
            var attempt = workers.submit(() -> shipments.insert(competing));
            // An uncommitted unique index entry can stall INSERT without a row-lock blocker ID.
            await().pollInSameThread().pollInterval(Duration.ofMillis(20)).atMost(Duration.ofSeconds(8))
                    .until(() -> jdbc.queryForObject("""
                            select count(*) from information_schema.sessions
                            where session_id <> session_id() and lower(executing_statement) like '%insert into shipment %'
                            """, Integer.class) == 1);
            return attempt;
        });
        assertThatExceptionOfType(ExecutionException.class).isThrownBy(() -> loser.get(20, TimeUnit.SECONDS))
                .havingCause().isInstanceOf(DataIntegrityViolationException.class)
                .withMessageContaining("UQ_SHIPMENT_QUOTE");
        assertThat(shipments.findById(competing.id())).isEmpty();
        assertThat(tracking.history(competing.id())).isEmpty();
        UUID id = jdbc.queryForObject("select id from shipment where quote_id = ?", UUID.class, quote.id());
        assertOnlyWinner(quote, shipments.findById(id).orElseThrow());
    }

    private void assertOnlyWinner(ShippingQuote original, Shipment shipment) {
        assertThat(jdbc.queryForList("select id from shipment where quote_id = ?", UUID.class, original.id()))
                .containsExactly(shipment.id());
        assertThat(shipments.findById(shipment.id())).contains(shipment);
        assertThat(shipment.status()).isEqualTo(ShipmentStatus.CREATED);
        assertThat(tracking.history(shipment.id())).containsExactly(shipment.initialTrackingEvent());
        assertThat(quotes.findById(original.id())).contains(consumed(original));
    }
}
