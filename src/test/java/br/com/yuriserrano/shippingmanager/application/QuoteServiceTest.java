package br.com.yuriserrano.shippingmanager.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;
import br.com.yuriserrano.shippingmanager.domain.pricing.EconomyShippingStrategy;
import br.com.yuriserrano.shippingmanager.domain.pricing.ExpressShippingStrategy;
import br.com.yuriserrano.shippingmanager.domain.pricing.ShippingStrategies;
import br.com.yuriserrano.shippingmanager.domain.pricing.StandardShippingStrategy;

import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.ECONOMY;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.EXPRESS;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.STANDARD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class QuoteServiceTest {

    private static final Instant CREATED = Instant.parse("2026-12-31T23:59:59.987654321Z");
    private static final PostalCode ORIGIN = new PostalCode("01001000");
    private static final PostalCode DESTINATION = new PostalCode("13010000");
    private static final PostalCodeLocation SAO_PAULO =
            new PostalCodeLocation(ORIGIN, "São Paulo", BrazilianState.SP, "3550308");
    private static final ShippingPackage PARCEL = new ShippingPackage(
            new BigDecimal("2.41"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);

    private final PostalCodeProvider provider = mock(PostalCodeProvider.class);
    private final ShippingStrategies strategies = new ShippingStrategies(List.of(
            new StandardShippingStrategy(), new EconomyShippingStrategy(), new ExpressShippingStrategy()));
    private final QuoteService service = new QuoteService(provider, strategies, Clock.fixed(CREATED, ZoneOffset.UTC));

    @ParameterizedTest
    @CsvSource({
            "01310100, São Paulo, SP, 3550308, LOCAL,    13.00, 3, 19.50, 2, 32.50, 1",
            "13010000, Campinas,  SP, 3509502, REGIONAL, 18.00, 5, 27.50, 3, 44.50, 2",
            "80010000, Curitiba,  PR, 4106902, NATIONAL, 25.00, 8, 37.50, 5, 57.50, 3"
    })
    void createsAnUnusedSnapshotOfAllEligibleTerms(String digits, String city, BrazilianState state,
            String municipality, ShippingZone zone, BigDecimal economyPrice, int economyDays,
            BigDecimal standardPrice, int standardDays, BigDecimal expressPrice, int expressDays) {
        var destination = new PostalCode(digits);
        when(provider.lookup(ORIGIN)).thenReturn(SAO_PAULO);
        when(provider.lookup(destination)).thenReturn(new PostalCodeLocation(destination, city, state, municipality));

        var quote = service.createQuote(ORIGIN, destination, PARCEL);

        var lookups = inOrder(provider);
        lookups.verify(provider).lookup(ORIGIN);
        lookups.verify(provider).lookup(destination);
        verifyNoMoreInteractions(provider);
        assertThat(quote.origin()).isEqualTo(ORIGIN);
        assertThat(quote.destination()).isEqualTo(destination);
        assertThat(quote.zone()).isEqualTo(zone);
        assertThat(quote.shippingPackage()).isEqualTo(PARCEL);
        assertThat(quote.chargeableWeightKg()).isEqualByComparingTo("2.5");
        assertThat(quote.options()).containsExactly(new ShippingOption(ECONOMY, economyPrice, economyDays),
                new ShippingOption(STANDARD, standardPrice, standardDays),
                new ShippingOption(EXPRESS, expressPrice, expressDays));
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> quote.options().clear());
        assertThat(quote.used()).isFalse();
        assertThat(quote.createdAt()).isEqualTo(CREATED);
        assertThat(quote.expiresAt()).isEqualTo(Instant.parse("2027-01-01T23:59:59.987654321Z"));
    }

    @Test
    void reusesAnIdenticalCodeOnlyWithinOneQuoteAndKeepsSnapshotsSeparate() {
        when(provider.lookup(ORIGIN)).thenReturn(SAO_PAULO);
        var sameCode = new PostalCode(ORIGIN.digits());
        var bulky = new ShippingPackage(BigDecimal.ONE, BigDecimal.valueOf(40),
                BigDecimal.valueOf(40), BigDecimal.valueOf(40));

        var first = service.createQuote(ORIGIN, sameCode, bulky);
        verify(provider).lookup(ORIGIN);
        var second = service.createQuote(ORIGIN, sameCode, PARCEL);

        verify(provider, times(2)).lookup(ORIGIN);
        verifyNoMoreInteractions(provider);
        assertThat(first.id()).isNotEqualTo(second.id());
        assertThat(first.zone()).isEqualTo(ShippingZone.LOCAL);
        assertThat(first.chargeableWeightKg()).isEqualByComparingTo("10.7");
        assertThat(first.options()).containsExactly(new ShippingOption(ECONOMY, new BigDecimal("29.40"), 3),
                new ShippingOption(STANDARD, new BigDecimal("44.10"), 2));
        assertThat(second.optionFor(EXPRESS)).contains(new ShippingOption(EXPRESS, new BigDecimal("32.50"), 1));
    }

    @Test
    void readsTheClockOnlyOnceAfterResolvingBothLocations() {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(CREATED);
        when(provider.lookup(ORIGIN)).thenReturn(SAO_PAULO);
        when(provider.lookup(DESTINATION)).thenReturn(
                new PostalCodeLocation(DESTINATION, "Campinas", BrazilianState.SP, "3509502"));

        var quote = new QuoteService(provider, strategies, clock).createQuote(ORIGIN, DESTINATION, PARCEL);

        var calls = inOrder(provider, clock);
        calls.verify(provider).lookup(ORIGIN);
        calls.verify(provider).lookup(DESTINATION);
        calls.verify(clock).instant();
        verifyNoMoreInteractions(provider, clock);
        assertThat(quote.createdAt()).isEqualTo(CREATED);
    }

    @ParameterizedTest
    @EnumSource(Reason.class)
    void stopsAtOriginAndPreservesTheFailure(Reason reason) {
        var failure = new PostalCodeLookupException(reason);
        when(provider.lookup(ORIGIN)).thenThrow(failure);

        assertThatThrownBy(() -> service.createQuote(ORIGIN, DESTINATION, PARCEL)).isSameAs(failure);
        verify(provider).lookup(ORIGIN);
        verifyNoMoreInteractions(provider);
    }

    @ParameterizedTest
    @EnumSource(Reason.class)
    void propagatesDestinationFailureWithoutRetryOrPartialResult(Reason reason) {
        var failure = new PostalCodeLookupException(reason);
        when(provider.lookup(ORIGIN)).thenReturn(SAO_PAULO);
        when(provider.lookup(DESTINATION)).thenThrow(failure);

        assertThatThrownBy(() -> service.createQuote(ORIGIN, DESTINATION, PARCEL)).isSameAs(failure);
        verify(provider).lookup(ORIGIN);
        verify(provider).lookup(DESTINATION);
        verifyNoMoreInteractions(provider);
    }

    @Test
    void refusesMissingOrMismatchedLocations() {
        when(provider.lookup(ORIGIN)).thenReturn(SAO_PAULO);
        when(provider.lookup(DESTINATION)).thenReturn(null, SAO_PAULO);

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatExceptionOfType(PostalCodeLookupException.class)
                    .isThrownBy(() -> service.createQuote(ORIGIN, DESTINATION, PARCEL))
                    .satisfies(error -> assertThat(error.reason()).isEqualTo(Reason.INVALID_LOCATION));
        }
    }

    @Test
    void validatesInputsBeforeAnyLookup() {
        assertThatNullPointerException().isThrownBy(() -> service.createQuote(null, DESTINATION, PARCEL));
        assertThatNullPointerException().isThrownBy(() -> service.createQuote(ORIGIN, null, PARCEL));
        assertThatNullPointerException().isThrownBy(() -> service.createQuote(ORIGIN, DESTINATION, null));
        verifyNoInteractions(provider);
    }
}
