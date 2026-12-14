package br.com.yuriserrano.shippingmanager.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;

import br.com.yuriserrano.shippingmanager.domain.InvalidShipmentTransitionException;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.*;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.*;
import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.quote;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class ShipmentTransitionTest extends LifecycleFixtures {

    @Test
    void rejectsInvalidInputsAndUnknownIds() {
        var shipment = create();
        assertFailure(() -> service.transition(null, CANCELLED), INVALID_INPUT);
        assertFailure(() -> service.transition(shipment.id(), null), INVALID_INPUT);
        assertFailure(() -> service.transition(UUID.randomUUID(), DISPATCHED), SHIPMENT_NOT_FOUND);
        assertCommitted(shipment, CREATED);
    }

    @Test
    void rejectsClockRegressionWithoutRewritingOrReorderingEvents() {
        var shipment = create();
        now.set(shipment.createdAt().plusSeconds(1));
        var dispatched = service.transition(shipment.id(), DISPATCHED);
        Instant recorded = now.get();

        now.set(recorded.minusNanos(1));
        assertFailure(() -> service.transition(shipment.id(), IN_TRANSIT), CLOCK_REGRESSION);
        assertCommitted(dispatched, CREATED, DISPATCHED);
        assertThat(tracking.history(shipment.id()).getLast().occurredAt()).isEqualTo(recorded);

        now.set(recorded);
        var transit = service.transition(shipment.id(), IN_TRANSIT);
        assertCommitted(transit, CREATED, DISPATCHED, IN_TRANSIT);
    }

    @Test
    void refusesToInventMissingHistoryOrExtendADivergentHistory() {
        var original = quote();
        quotes.insert(original);
        var shipment = new Shipment(UUID.randomUUID(), original.asConsumed(), PersistenceFixtures.STANDARD,
                now.get(), CREATED);
        shipments.insert(shipment);

        assertFailure(() -> service.transition(shipment.id(), DISPATCHED), INCONSISTENT_HISTORY);
        assertThat(tracking.history(shipment.id())).isEmpty();
        var different = new TrackingEvent(shipment.id(), CANCELLED, now.get());
        tracking.append(different);
        assertFailure(() -> service.transition(shipment.id(), DISPATCHED), INCONSISTENT_HISTORY);
        assertThat(shipments.findById(shipment.id())).contains(shipment);
        assertThat(tracking.history(shipment.id())).containsExactly(different);
    }

    @ParameterizedTest
    @EnumSource(value = ShipmentStatus.class, names = {"DISPATCHED", "CANCELLED"})
    void failedEventRestoresTheFlushedStatusAndLeavesTheOriginalHistory(ShipmentStatus target) {
        var shipment = create();
        failEventAfterFlushedStatus(target);
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> service.transition(shipment.id(), target));
        assertCommitted(shipment, CREATED);
    }

    @Test
    void repositoryRejectsUnlockedWritesAndChangedContractTerms() {
        var shipment = create();
        assertThatExceptionOfType(InvalidDataAccessApiUsageException.class).isThrownBy(() ->
                transaction.executeWithoutResult(status -> shipments.applyTransition(shipment.transitionTo(DISPATCHED))));
        var altered = new Shipment(shipment.id(), shipment.quote(), PersistenceFixtures.EXPRESS,
                shipment.createdAt(), DISPATCHED);
        assertThatExceptionOfType(InvalidDataAccessApiUsageException.class).isThrownBy(() ->
                transaction.executeWithoutResult(status -> {
                    shipments.lockForTransition(shipment.id()).orElseThrow();
                    shipments.applyTransition(altered);
                }));
        assertCommitted(shipment, CREATED);
    }

    @ParameterizedTest
    @CsvSource({"DISPATCHED, DISPATCHED", "DISPATCHED, CANCELLED", "CANCELLED, DISPATCHED"})
    void competingTransitionRechecksTheCommittedWinner(ShipmentStatus winner, ShipmentStatus loser) {
        var original = create();
        var waiting = transaction.execute(status -> {
            service.transition(original.id(), winner);
            var other = workers.submit(() -> service.transition(original.id(), loser));
            awaitWaiters(1);
            return other;
        });

        assertThatExceptionOfType(ExecutionException.class).isThrownBy(() -> waiting.get(20, TimeUnit.SECONDS))
                .havingCause().isInstanceOfSatisfying(InvalidShipmentTransitionException.class, error -> {
                    assertThat(error.current()).isEqualTo(winner);
                    assertThat(error.target()).isEqualTo(loser);
                });
        assertCommitted(original.transitionTo(winner), CREATED, winner);
    }

    @Test
    void overlappingSequentialStepsBothCommitDespiteACachedOlderSnapshot() throws Exception {
        var original = create();
        var waiting = transaction.execute(status -> {
            service.transition(original.id(), DISPATCHED);
            var other = workers.submit(() -> transaction.execute(tx -> {
                assertThat(shipments.findById(original.id())).contains(original);
                return service.transition(original.id(), IN_TRANSIT);
            }));
            awaitWaiters(1);
            return other;
        });

        var result = waiting.get(20, TimeUnit.SECONDS);
        assertThat(result).isEqualTo(original.transitionTo(DISPATCHED).transitionTo(IN_TRANSIT));
        assertCommitted(result, CREATED, DISPATCHED, IN_TRANSIT);
    }

    @Test
    void independentShipmentCanCommitWhileTheFirstIsStillLocked() {
        var first = create();
        var second = create();
        transaction.executeWithoutResult(status -> {
            service.transition(first.id(), DISPATCHED);
            var other = workers.submit(() -> service.transition(second.id(), CANCELLED));
            try {
                assertThat(other.get(8, TimeUnit.SECONDS)).isEqualTo(second.transitionTo(CANCELLED));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            } catch (ExecutionException | java.util.concurrent.TimeoutException e) {
                throw new AssertionError(e);
            }
        });
        assertCommitted(first.transitionTo(DISPATCHED), CREATED, DISPATCHED);
        assertCommitted(second.transitionTo(CANCELLED), CREATED, CANCELLED);
    }

    @Test
    void cancelledShipmentKeepsItsQuoteUnavailableToCompetingRequests() {
        var shipment = create();
        var cancelled = service.transition(shipment.id(), CANCELLED);
        var attempts = transaction.execute(status -> {
            UUID quoteId = shipment.quote().id();
            quotes.lockForShipment(quoteId).orElseThrow();
            var waiting = List.of(
                    workers.submit(() -> service.create(quoteId, ShippingMethod.STANDARD)),
                    workers.submit(() -> service.create(quoteId, ShippingMethod.EXPRESS)));
            awaitWaiters(2);
            return waiting;
        });
        attempts.forEach(attempt -> assertCompetingFailure(attempt, QUOTE_ALREADY_USED));
        assertCommitted(cancelled, CREATED, CANCELLED);
    }

    private Shipment create() {
        var quote = quote();
        quotes.insert(quote);
        return service.create(quote.id(), ShippingMethod.STANDARD);
    }

    private void assertCommitted(Shipment expected, ShipmentStatus... statuses) {
        assertThat(shipments.findById(expected.id())).contains(expected);
        assertThat(quotes.findById(expected.quote().id())).contains(expected.quote());
        var events = tracking.history(expected.id());
        assertThat(events).extracting(TrackingEvent::status).containsExactly(statuses);
        assertThat(events.getLast().status()).isEqualTo(expected.status());
        assertThat(events).allMatch(event -> event.shipmentId().equals(expected.id()));
    }
}
