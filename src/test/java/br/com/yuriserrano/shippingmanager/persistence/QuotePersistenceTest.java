package br.com.yuriserrano.shippingmanager.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;

import br.com.yuriserrano.shippingmanager.application.QuoteRepository;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;
import br.com.yuriserrano.shippingmanager.domain.pricing.EconomyShippingStrategy;
import br.com.yuriserrano.shippingmanager.domain.pricing.ExpressShippingStrategy;

import static br.com.yuriserrano.shippingmanager.persistence.PersistenceFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@SpringBootTest
class QuotePersistenceTest {

    @Autowired
    private QuoteRepository quotes;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void validatesTheMigratedInMemorySchema(@Autowired Flyway flyway, @Autowired EntityManagerFactory factory) {
        assertThat(jdbc.queryForObject("select database_path()", String.class)).isNull();
        flyway.validate();
        assertThat(flyway.info().applied()[0].getScript()).isEqualTo("V1__create_shipping_quotes.sql");
        assertThat(factory.getProperties()).containsEntry("hibernate.hbm2ddl.auto", "validate");
        assertThat(jdbc.queryForObject("""
                select datetime_precision from information_schema.columns
                where table_name = 'SHIPPING_QUOTE' and column_name = 'CREATED_AT'
                  and data_type = 'TIMESTAMP WITH TIME ZONE'
                """, Integer.class)).isEqualTo(9);
        assertThat(jdbc.queryForObject("""
                select numeric_scale from information_schema.columns
                where table_name = 'SHIPPING_OPTION' and column_name = 'PRICE_BRL'
                """, Integer.class)).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({
            "1.0999999999999999999, 10, 10, 10, 1.1, true, 10.20",
            "1.1000000000000000000, 10.00, 10, 10, 1.1, true, 10.20",
            "1.1000000000000000001, 10, 10, 10, 1.2, true, 10.40",
            "1E-1000000, 1, 1, 1, 0.1, true, 8.20",
            "10.000, 60, 50, 20, 10.0, true, 28.00",
            "10.00000000000000000001, 10, 10, 10, 10.1, false, 28.20",
            "1, 60, 50, 20.000000000000000000000000000000000001, 10.1, false, 28.20",
            "1, 60.00000000000000001, 10, 10, 1.1, false, 10.20",
            "1, 60, 60, 49.9999999999999999999, 30.0, false, 68.00",
            "1, 60, 60, 50, 30.0, false, 68.00",
            "30, 100, 98.9999999999999999999, 1.0000000000000000001, 30.0, false, 68.00"
    })
    void preservesMeasurementsAndBusinessBoundaries(String actual, String length, String width, String height,
            String chargeable, boolean eligible, BigDecimal economyPrice) {
        var parcel = parcel(actual, length, width, height);
        var original = quote(parcel, eligible ? List.of(ECONOMY, STANDARD, EXPRESS) : List.of(ECONOMY, STANDARD));
        quotes.insert(original);

        var stored = quotes.findById(original.id()).orElseThrow();

        assertThat(stored).isEqualTo(original);
        assertThat(stored.chargeableWeightKg()).isEqualTo(new BigDecimal(chargeable));
        assertThat(stored.optionFor(ShippingMethod.EXPRESS).isPresent()).isEqualTo(eligible);
        assertThat(new ExpressShippingStrategy().supports(stored.shippingPackage())).isEqualTo(eligible);
        assertThat(new EconomyShippingStrategy().calculate(stored.shippingPackage(), stored.zone()).price())
                .isEqualTo(economyPrice);
        assertThat(stored.options().getFirst().currency()).isEqualTo(Currency.getInstance("BRL"));
    }

    @Test
    void retainsExpiredTermsAndNanosecondBoundariesAcrossIndependentReads() {
        var first = quote();
        var second = quote(PARCEL, List.of(STANDARD));
        quotes.insert(first);
        quotes.insert(second);
        var stored = quotes.findById(first.id()).orElseThrow();
        Instant expires = Instant.parse("2027-01-01T23:59:59.123456789Z");

        assertThat(stored.createdAt()).isEqualTo(CREATED);
        assertThat(stored.expiresAt()).isEqualTo(expires);
        assertThat(stored.canCreateShipmentAt(CREATED)).isTrue();
        assertThat(stored.canCreateShipmentAt(expires.minusNanos(1))).isTrue();
        assertThat(stored.isExpiredAt(expires)).isTrue();
        assertThat(stored.isExpiredAt(expires.plusNanos(1))).isTrue();
        assertThat(stored.options()).containsExactly(ECONOMY, STANDARD, EXPRESS);
        assertThat(quotes.findById(second.id())).contains(second);
        assertThat(quotes.findById(UUID.randomUUID())).isEmpty();
    }

    @Test
    void preventsReplacementsAndStandaloneConsumption() {
        var original = quote();
        quotes.insert(original);
        var replacement = new ShippingQuote(original.id(), original.origin(), original.destination(),
                original.zone(), PARCEL, List.of(STANDARD), CREATED, false);
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> quotes.insert(replacement));
        assertThatExceptionOfType(InvalidDataAccessApiUsageException.class)
                .isThrownBy(() -> quotes.insert(consumed(quote())))
                .withCauseInstanceOf(IllegalArgumentException.class);
        assertThat(quotes.findById(original.id())).contains(original);
    }

    @Test
    void rejectsInvalidMeasurementsDuringReconstruction() {
        var original = quote();
        quotes.insert(original);
        jdbc.update("update shipping_quote set width_cm = '100.01' where id = ?", original.id());
        assertThatExceptionOfType(InvalidDataAccessApiUsageException.class)
                .isThrownBy(() -> quotes.findById(original.id()))
                .withCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rollsBackTheParentAndPriorOptionsWhenTheDatabaseRejectsAnOption() {
        var original = quote();
        jdbc.execute("alter table shipping_option add constraint reject_fixture check "
                + "(quote_id <> '" + original.id() + "' or method <> 'STANDARD')");
        try {
            assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> quotes.insert(original));
            assertThat(quotes.findById(original.id())).isEmpty();
            assertThat(jdbc.queryForObject("select count(*) from shipping_option where quote_id = ?",
                    Integer.class, original.id())).isZero();
        } finally {
            jdbc.execute("alter table shipping_option drop constraint reject_fixture");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"zone = 'UNKNOWN'", "origin = '12X'", "destination = null", "created_at = null"})
    void rejectsInvalidQuoteColumns(String assignment) {
        var original = quote();
        quotes.insert(original);
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("update shipping_quote set " + assignment + " where id = ?", original.id()));
        assertThat(quotes.findById(original.id())).contains(original);
    }

    @Test
    void enforcesOptionKeysAndValuesInSql() {
        var original = quote();
        quotes.insert(original);
        String insert = "insert into shipping_option (quote_id, method, price_brl, estimated_business_days)"
                + " values (?, ?, ?, ?)";
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update(insert, original.id(), "STANDARD", 25, 1));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update(insert, UUID.randomUUID(), "STANDARD", 25, 1));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update(insert, original.id(), "OTHER", 25, 1));
        for (String assignment : List.of("price_brl = 0", "estimated_business_days = 0")) {
            assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                    jdbc.update("update shipping_option set " + assignment + " where quote_id = ?", original.id()));
        }
    }
}
