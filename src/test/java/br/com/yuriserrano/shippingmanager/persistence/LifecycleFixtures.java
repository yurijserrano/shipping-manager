package br.com.yuriserrano.shippingmanager.persistence;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.yuriserrano.shippingmanager.application.PostalCodeProvider;
import br.com.yuriserrano.shippingmanager.application.QuoteRepository;
import br.com.yuriserrano.shippingmanager.application.ShipmentException;
import br.com.yuriserrano.shippingmanager.application.ShipmentRepository;
import br.com.yuriserrano.shippingmanager.application.ShipmentService;
import br.com.yuriserrano.shippingmanager.application.TrackingRepository;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.CREATED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 15000")
abstract class LifecycleFixtures {

    @Autowired
    ShipmentService service;
    @Autowired
    QuoteRepository quotes;
    @Autowired
    ShipmentRepository shipments;
    @MockitoSpyBean
    TrackingRepository tracking;
    @MockitoBean(enforceOverride = true)
    PostalCodeProvider provider;
    @MockitoBean(enforceOverride = true)
    Clock clock;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate transaction;

    final AtomicReference<Instant> now = new AtomicReference<>(CREATED.plusNanos(1));
    final ExecutorService workers = Executors.newFixedThreadPool(3);

    @BeforeEach
    void controlClock() {
        when(clock.instant()).thenAnswer(call -> now.get());
    }

    @AfterEach
    void closeWorkers() throws InterruptedException {
        workers.shutdownNow();
        assertThat(workers.awaitTermination(20, TimeUnit.SECONDS)).isTrue();
    }

    /** Observe actual blocked H2 sessions before the owning transaction releases its row. */
    void awaitWaiters(int count) {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        await().pollInSameThread().pollInterval(Duration.ofMillis(20)).atMost(Duration.ofSeconds(8))
                .until(() -> jdbc.queryForObject("""
                        select count(*) from information_schema.sessions
                        where blocker_id = session_id() and session_state = 'BLOCKED'
                        """, Integer.class) == count);
    }

    void failEventAfterFlushedStatus(ShipmentStatus expected) {
        doAnswer(call -> {
            TrackingEvent event = call.getArgument(0);
            assertThat(event.status()).isEqualTo(expected);
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertThat(jdbc.queryForObject("select status from shipment where id = ?", String.class,
                    event.shipmentId())).isEqualTo(expected.name());
            jdbc.update("insert into tracking_event (shipment_id, status, occurred_at) values (?, 'INVALID', ?)",
                    event.shipmentId(), event.occurredAt());
            throw new AssertionError("Database accepted an invalid status");
        }).when(tracking).append(any());
    }

    void assertNoShipment(UUID quoteId) {
        assertThat(jdbc.queryForObject("select count(*) from shipment where quote_id = ?", Integer.class, quoteId))
                .isZero();
    }

    void assertFailure(Runnable operation, ShipmentException.Reason reason) {
        assertThatExceptionOfType(ShipmentException.class).isThrownBy(operation::run)
                .satisfies(error -> assertThat(error.reason()).isEqualTo(reason));
    }

    void assertCompetingFailure(Future<?> future, ShipmentException.Reason reason) {
        assertThatExceptionOfType(ExecutionException.class).isThrownBy(() -> future.get(20, TimeUnit.SECONDS))
                .havingCause().isInstanceOfSatisfying(ShipmentException.class,
                        error -> assertThat(error.reason()).isEqualTo(reason));
    }
}
