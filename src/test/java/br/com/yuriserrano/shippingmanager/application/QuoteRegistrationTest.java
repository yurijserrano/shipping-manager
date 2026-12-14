package br.com.yuriserrano.shippingmanager.application;

import java.math.BigDecimal;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
class QuoteRegistrationTest {

    private static final PostalCode ORIGIN = new PostalCode("01001000");
    private static final PostalCodeLocation FROM =
            new PostalCodeLocation(ORIGIN, "São Paulo", BrazilianState.SP, "3550308");
    private static final ShippingPackage PARCEL = new ShippingPackage(
            new BigDecimal("2.41"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);

    @MockitoBean(enforceOverride = true)
    private PostalCodeProvider provider;
    @Autowired
    private QuoteRegistration registration;
    @Autowired
    private DataSource dataSource;

    @ParameterizedTest
    @CsvSource({
            "13010000, Campinas, SP, 3509502, REGIONAL",
            "80010000, Curitiba, PR, 4106902, NATIONAL"
    })
    void finishesBothLookupsBeforeWritingAndReadsWithoutAProvider(String digits, String city,
            BrazilianState state, String municipality, ShippingZone zone) {
        var destination = new PostalCode(digits);
        when(provider.lookup(ORIGIN)).thenAnswer(call -> outsideTransaction(FROM));
        when(provider.lookup(destination)).thenAnswer(call ->
                outsideTransaction(new PostalCodeLocation(destination, city, state, municipality)));

        var quote = registration.register(ORIGIN, destination, PARCEL);
        assertThat(quote.zone()).isEqualTo(zone);
        assertThat(registration.findById(quote.id())).contains(quote);
        assertThat(registration.findById(UUID.randomUUID())).isEmpty();
        verify(provider).lookup(ORIGIN);
        verify(provider).lookup(destination);
        verifyNoMoreInteractions(provider);
    }

    private PostalCodeLocation outsideTransaction(PostalCodeLocation location) {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        assertThat(TransactionSynchronizationManager.hasResource(dataSource)).isFalse();
        return location;
    }

    @Test
    void failedDestinationLeavesBothTablesUntouched(@Autowired JdbcTemplate jdbc) {
        var destination = new PostalCode("99999999");
        var failure = new PostalCodeLookupException(PostalCodeLookupException.Reason.NOT_FOUND);
        when(provider.lookup(ORIGIN)).thenReturn(FROM);
        when(provider.lookup(destination)).thenThrow(failure);
        String parents = "select count(*) from shipping_quote";
        String options = "select count(*) from shipping_option";
        Long before = jdbc.queryForObject(parents, Long.class);
        Long terms = jdbc.queryForObject(options, Long.class);

        assertThatThrownBy(() -> registration.register(ORIGIN, destination, PARCEL)).isSameAs(failure);

        assertThat(jdbc.queryForObject(parents, Long.class)).isEqualTo(before);
        assertThat(jdbc.queryForObject(options, Long.class)).isEqualTo(terms);
    }

    @Test
    @Transactional
    void refusesAnAmbientTransactionBeforeLookup() {
        assertThatExceptionOfType(IllegalTransactionStateException.class)
                .isThrownBy(() -> registration.register(ORIGIN, ORIGIN, PARCEL));
        verifyNoInteractions(provider);
    }
}
