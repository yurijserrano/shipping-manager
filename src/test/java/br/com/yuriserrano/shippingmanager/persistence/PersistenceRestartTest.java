package br.com.yuriserrano.shippingmanager.persistence;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import br.com.yuriserrano.shippingmanager.ShippingManagerApplication;
import br.com.yuriserrano.shippingmanager.application.QuoteRepository;
import br.com.yuriserrano.shippingmanager.application.ShipmentRepository;
import br.com.yuriserrano.shippingmanager.application.TrackingRepository;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

class PersistenceRestartTest {

    @Test
    void reopensTheMigratedFileWithIndependentSpringContexts(@TempDir Path directory) throws IOException {
        Path stem = directory.resolve("shipping");
        Path file = directory.resolve("shipping.mv.db");
        var original = quote();
        var other = quote(parcel("1", "60", "50", "20.00000000000000000001"), List.of(ECONOMY, STANDARD));
        var shipment = new Shipment(UUID.randomUUID(), consumed(original), STANDARD,
                CREATED.plusNanos(1), ShipmentStatus.DISPATCHED);
        var initial = shipment.initialTrackingEvent();
        var dispatched = new TrackingEvent(shipment.id(), ShipmentStatus.DISPATCHED, shipment.createdAt());

        HikariDataSource firstPool;
        List<Integer> checksums;
        try (var first = open(stem)) {
            firstPool = first.getBean(HikariDataSource.class);
            assertThat(file).isRegularFile();
            checksums = validatedChecksums(first.getBean(Flyway.class));
            var quotes = first.getBean(QuoteRepository.class);
            quotes.insert(original);
            quotes.insert(other);
            first.getBean(ShipmentRepository.class).insert(shipment);
            var tracking = first.getBean(TrackingRepository.class);
            tracking.append(initial);
            tracking.append(dispatched);
        }
        assertThat(firstPool.isClosed()).isTrue();

        HikariDataSource secondPool;
        try (var second = open(stem)) {
            secondPool = second.getBean(HikariDataSource.class);
            assertThat(secondPool).isNotSameAs(firstPool);
            assertThat(validatedChecksums(second.getBean(Flyway.class))).isEqualTo(checksums);
            var quotes = second.getBean(QuoteRepository.class);
            assertThat(quotes.findById(original.id())).contains(consumed(original));
            var restored = quotes.findById(other.id()).orElseThrow();
            assertThat(restored).isEqualTo(other);
            assertThat(restored.chargeableWeightKg()).isEqualByComparingTo("10.1");
            assertThat(restored.expiresAt()).isEqualTo(Instant.parse("2027-01-01T23:59:59.123456789Z"));
            assertThat(second.getBean(ShipmentRepository.class).findById(shipment.id())).contains(shipment);
            assertThat(second.getBean(TrackingRepository.class).history(shipment.id()))
                    .containsExactly(initial, dispatched);
            var jdbc = second.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("select count(*) from shipping_option", Integer.class)).isEqualTo(5);
            assertThat(jdbc.queryForList("""
                    select datetime_precision from information_schema.columns
                    where table_name in ('SHIPPING_QUOTE', 'SHIPMENT', 'TRACKING_EVENT')
                      and data_type = 'TIMESTAMP WITH TIME ZONE'
                    """, Integer.class)).containsExactly(9, 9, 9);
        }
        assertThat(secondPool.isClosed()).isTrue();
        Files.delete(file);
        assertThat(directory).isEmptyDirectory();
    }

    private static ConfigurableApplicationContext open(Path stem) {
        // Load the normal file configuration, bypassing the in-memory test override.
        return SpringApplication.run(ShippingManagerApplication.class,
                "--server.port=0",
                "--spring.config.location=classpath:/application.properties",
                "--shipping.database.path=" + stem.toAbsolutePath().toString().replace('\\', '/'));
    }

    private static List<Integer> validatedChecksums(Flyway flyway) {
        flyway.validate();
        var applied = List.of(flyway.info().applied());
        assertThat(applied).extracting(MigrationInfo::getScript).containsExactly(
                "V1__create_shipping_quotes.sql", "V2__create_shipments.sql", "V3__create_tracking_events.sql");
        return applied.stream().map(MigrationInfo::getChecksum).toList();
    }

    @Test
    void upgradesPopulatedVersionOneWithoutReplacingItsRecords(@TempDir Path directory) {
        String path = directory.resolve("upgrade").toAbsolutePath().toString().replace('\\', '/');
        var source = new DriverManagerDataSource("jdbc:h2:file:" + path);
        var first = Flyway.configure().dataSource(source).target("1").load();
        first.migrate();
        var jdbc = new JdbcTemplate(source);
        var id = UUID.randomUUID();
        jdbc.update("""
                insert into shipping_quote (id, origin, destination, zone, actual_weight_kg,
                                            length_cm, width_cm, height_cm, created_at)
                values (?, '01001000', '01310100', 'LOCAL', '1.1000000000000000001', '1', '1', '1', ?)
                """, id, CREATED);
        jdbc.update("""
                insert into shipping_option (quote_id, method, price_brl, estimated_business_days)
                values (?, 'STANDARD', 17.89, 6)
                """, id);

        var latest = Flyway.configure().dataSource(source).load();
        latest.migrate();
        validatedChecksums(latest);
        assertThat(jdbc.queryForObject("""
                select q.actual_weight_kg from shipping_quote q join shipping_option o on q.id = o.quote_id
                where q.id = ? and q.created_at = ? and o.method = 'STANDARD'
                  and o.price_brl = 17.89 and o.estimated_business_days = 6
                """, String.class, id, CREATED)).isEqualTo("1.1000000000000000001");
    }
}
