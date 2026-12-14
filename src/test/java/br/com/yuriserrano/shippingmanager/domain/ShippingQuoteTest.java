package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.ECONOMY;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.EXPRESS;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.STANDARD;
import static br.com.yuriserrano.shippingmanager.domain.ShippingZone.NATIONAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShippingQuoteTest {
    private static final UUID ID = UUID.fromString("4e3db205-2899-4b3a-a937-a7e6a685df50");
    private static final PostalCode SALVADOR = new PostalCode("40020000");
    private static final PostalCode SAO_PAULO = new PostalCode("01001000");
    private static final ShippingPackage PARCEL = new ShippingPackage(
            new BigDecimal("1.01"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);
    private static final ShippingOption ECONOMY_OPTION = new ShippingOption(ECONOMY, new BigDecimal("22.20"), 8);
    private static final ShippingOption STANDARD_OPTION = new ShippingOption(STANDARD, new BigDecimal("33.30"), 5);
    private static final List<ShippingOption> OPTIONS = List.of(ECONOMY_OPTION, STANDARD_OPTION);
    private static final Instant CREATED = Instant.parse("2026-12-31T23:59:59.123456789Z");

    @Test
    void retainsRouteAndPackageAndDerivesWeightAndExpiration() {
        var quote = quote(OPTIONS, CREATED, false);
        assertThat(quote.id()).isEqualTo(ID);
        assertThat(quote.origin()).isEqualTo(SALVADOR);
        assertThat(quote.destination()).isEqualTo(SAO_PAULO);
        assertThat(quote.zone()).isEqualTo(NATIONAL);
        assertThat(quote.shippingPackage()).isEqualTo(PARCEL);
        assertThat(quote.chargeableWeightKg()).isEqualByComparingTo("1.1");
        assertThat(quote.createdAt()).isEqualTo(CREATED);
        assertThat(quote.expiresAt()).isEqualTo(Instant.parse("2027-01-01T23:59:59.123456789Z"));
        assertThat(quote.used()).isFalse();
    }

    @Test
    void keepsOriginalOptionsAccessibleAfterUse() {
        var quote = quote(OPTIONS, CREATED, true);
        assertThat(quote.used()).isTrue();
        assertThat(quote.optionFor(ECONOMY)).contains(ECONOMY_OPTION);
        assertThat(quote.optionFor(STANDARD)).contains(STANDARD_OPTION);
        assertThat(quote.optionFor(EXPRESS)).isEmpty();
        assertThatNullPointerException().isThrownBy(() -> quote.optionFor(null));
    }

    @Test
    void protectsOptionsFromBothInputAndOutputMutation() {
        var source = new ArrayList<>(OPTIONS);
        var quote = quote(source, CREATED, false);
        source.clear();
        assertThat(quote.options()).containsExactly(ECONOMY_OPTION, STANDARD_OPTION);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> quote.options().clear());
    }

    @Test
    void requiresIdentityRoutePackageAndTimestamp() {
        assertThatNullPointerException().isThrownBy(() ->
                new ShippingQuote(null, SALVADOR, SAO_PAULO, NATIONAL, PARCEL, OPTIONS, CREATED, false));
        assertThatNullPointerException().isThrownBy(() ->
                new ShippingQuote(ID, null, SAO_PAULO, NATIONAL, PARCEL, OPTIONS, CREATED, false));
        assertThatNullPointerException().isThrownBy(() ->
                new ShippingQuote(ID, SALVADOR, null, NATIONAL, PARCEL, OPTIONS, CREATED, false));
        assertThatNullPointerException().isThrownBy(() ->
                new ShippingQuote(ID, SALVADOR, SAO_PAULO, null, PARCEL, OPTIONS, CREATED, false));
        assertThatNullPointerException().isThrownBy(() ->
                new ShippingQuote(ID, SALVADOR, SAO_PAULO, NATIONAL, null, OPTIONS, CREATED, false));
        assertThatNullPointerException().isThrownBy(() -> quote(OPTIONS, null, false));
    }

    @Test
    void requiresAtLeastOneCompleteOption() {
        assertThatNullPointerException().isThrownBy(() -> quote(null, CREATED, false));
        assertThatNullPointerException().isThrownBy(() -> quote(Arrays.asList(ECONOMY_OPTION, null), CREATED, false));
        assertThatIllegalArgumentException().isThrownBy(() -> quote(List.of(), CREATED, false));
        assertThat(quote(List.of(ECONOMY_OPTION), CREATED, false).options()).containsExactly(ECONOMY_OPTION);
    }

    @Test
    void rejectsDuplicateMethodsEvenAtDifferentPrices() {
        var other = new ShippingOption(ECONOMY, new BigDecimal("25"), 8);
        assertThatIllegalArgumentException().isThrownBy(() -> quote(List.of(ECONOMY_OPTION, other), CREATED, false));
    }

    @Test
    void expirationMustFitInAnInstant() {
        Instant latest = Instant.MAX.minus(Duration.ofHours(24));
        assertThat(quote(OPTIONS, latest, false).expiresAt()).isEqualTo(Instant.MAX);
        assertThatIllegalArgumentException().isThrownBy(() -> quote(OPTIONS, latest.plusNanos(1), false));
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-31T23:59:59.123456788Z, false, false",
            "2026-12-31T23:59:59.123456789Z, true,  false",
            "2027-01-01T00:00:00Z,           true,  false",
            "2027-01-01T23:59:59.123456788Z, true,  false",
            "2027-01-01T23:59:59.123456789Z, false, true",
            "2027-01-01T23:59:59.123456790Z, false, true"
    })
    void separatesTemporalValidityFromUsageAcrossYearEnd(Instant instant, boolean withinPeriod, boolean expired) {
        var unused = quote(OPTIONS, CREATED, false);
        var consumed = quote(OPTIONS, CREATED, true);

        assertThat(unused.isExpiredAt(instant)).isEqualTo(expired);
        assertThat(consumed.isExpiredAt(instant)).isEqualTo(expired);
        assertThat(unused.isWithinValidityPeriod(instant)).isEqualTo(withinPeriod);
        assertThat(consumed.isWithinValidityPeriod(instant)).isEqualTo(withinPeriod);
        assertThat(unused.canCreateShipmentAt(instant)).isEqualTo(withinPeriod);
        assertThat(consumed.canCreateShipmentAt(instant)).isFalse();
        assertThat(unused.options()).isEqualTo(OPTIONS);
        assertThat(consumed.optionFor(STANDARD)).contains(STANDARD_OPTION);
    }

    @Test
    void requiresAnEvaluationTimeEvenAfterUse() {
        var consumed = quote(OPTIONS, CREATED, true);
        assertThatNullPointerException().isThrownBy(() -> consumed.isExpiredAt(null));
        assertThatNullPointerException().isThrownBy(() -> consumed.isWithinValidityPeriod(null));
        assertThatNullPointerException().isThrownBy(() -> consumed.canCreateShipmentAt(null));
    }

    private static ShippingQuote quote(List<ShippingOption> options, Instant createdAt, boolean used) {
        return new ShippingQuote(ID, SALVADOR, SAO_PAULO, NATIONAL, PARCEL, options, createdAt, used);
    }
}
