package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.CANCELLED;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.CREATED;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.DELIVERED;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.DISPATCHED;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.IN_TRANSIT;
import static br.com.yuriserrano.shippingmanager.domain.ShipmentStatus.OUT_FOR_DELIVERY;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.ECONOMY;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.EXPRESS;
import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.STANDARD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShipmentTest {
    private static final UUID ID = UUID.fromString("96a5792f-b684-40f0-aeca-c7a0cbd3de61");
    private static final UUID QUOTE_ID = UUID.fromString("b86f2571-6b97-4f7c-8ec1-93d61cea9817");
    private static final Instant QUOTED = Instant.parse("2026-12-14T08:00:00Z");
    private static final Instant SHIPPED = QUOTED.plusSeconds(60);
    private static final ShippingOption OPTION = new ShippingOption(STANDARD, new BigDecimal("15.00"), 2);
    private static final ShippingQuote USED_QUOTE = quote(List.of(OPTION), true);

    @Test
    void preservesQuoteAndSelectedTermsAfterCancellation() {
        var source = new ArrayList<>(List.of(new ShippingOption(ECONOMY, BigDecimal.TEN, 3), OPTION));
        var shipment = new Shipment(ID, quote(source, true), OPTION, SHIPPED, CANCELLED);
        source.set(1, new ShippingOption(STANDARD, new BigDecimal("18.50"), 4));

        assertThat(shipment.id()).isEqualTo(ID);
        assertThat(shipment.status()).isEqualTo(CANCELLED);
        assertThat(shipment.quote().id()).isEqualTo(QUOTE_ID);
        assertThat(shipment.quote().used()).isTrue();
        assertThat(shipment.quote().optionFor(STANDARD)).contains(OPTION);
        assertThat(shipment.selectedOption().method()).isEqualTo(STANDARD);
        assertThat(shipment.selectedOption().price()).isEqualTo(new BigDecimal("15.00"));
        assertThat(shipment.selectedOption().estimatedBusinessDays()).isEqualTo(2);
        assertThat(shipment.initialTrackingEvent()).isEqualTo(new TrackingEvent(ID, CREATED, SHIPPED));
    }

    @Test
    void acceptsEquivalentTermsAndCreatesTheInitialEventAtShipmentTime() {
        var equivalent = new ShippingOption(STANDARD, new BigDecimal("15"), 2);
        var shipment = new Shipment(ID, USED_QUOTE, equivalent, SHIPPED, CREATED);
        assertThat(shipment.createdAt()).isEqualTo(SHIPPED);
        assertThat(shipment.initialTrackingEvent()).isEqualTo(new TrackingEvent(ID, CREATED, SHIPPED));
    }

    @Test
    void rejectsUnavailableMethodsAndAlteredPricesOrEstimates() {
        for (var invalid : List.of(
                new ShippingOption(EXPRESS, OPTION.price(), 2),
                new ShippingOption(STANDARD, new BigDecimal("15.01"), 2),
                new ShippingOption(STANDARD, OPTION.price(), 3))) {
            assertThatIllegalArgumentException().isThrownBy(() ->
                    new Shipment(ID, USED_QUOTE, invalid, SHIPPED, CREATED));
        }
    }

    @Test
    void existingShipmentCannotReferenceAnUnusedQuote() {
        var unused = quote(List.of(OPTION), false);
        assertThatIllegalArgumentException().isThrownBy(() -> new Shipment(ID, unused, OPTION, SHIPPED, CREATED));
    }

    @Test
    void includesQuoteCreationAndExcludesExpiration() {
        Instant expiry = USED_QUOTE.expiresAt();
        assertThat(new Shipment(ID, USED_QUOTE, OPTION, QUOTED, CREATED).createdAt()).isEqualTo(QUOTED);
        assertThat(new Shipment(ID, USED_QUOTE, OPTION, expiry.minusNanos(1), CREATED).createdAt())
                .isEqualTo(expiry.minusNanos(1));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new Shipment(ID, USED_QUOTE, OPTION, QUOTED.minusNanos(1), CREATED));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new Shipment(ID, USED_QUOTE, OPTION, expiry, CREATED));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new Shipment(ID, USED_QUOTE, OPTION, expiry.plusNanos(1), CREATED));
    }

    @Test
    void rejectsIncompleteShipments() {
        assertThatNullPointerException().isThrownBy(() -> new Shipment(null, USED_QUOTE, OPTION, SHIPPED, CREATED));
        assertThatNullPointerException().isThrownBy(() -> new Shipment(ID, null, OPTION, SHIPPED, CREATED));
        assertThatNullPointerException().isThrownBy(() -> new Shipment(ID, USED_QUOTE, null, SHIPPED, CREATED));
        assertThatNullPointerException().isThrownBy(() -> new Shipment(ID, USED_QUOTE, OPTION, null, CREATED));
        assertThatNullPointerException().isThrownBy(() -> new Shipment(ID, USED_QUOTE, OPTION, SHIPPED, null));
    }

    private static Stream<Arguments> transitions() {
        var expected = Map.of(CREATED, List.of(DISPATCHED, CANCELLED),
                DISPATCHED, List.of(IN_TRANSIT), IN_TRANSIT, List.of(OUT_FOR_DELIVERY),
                OUT_FOR_DELIVERY, List.of(DELIVERED));
        return Arrays.stream(ShipmentStatus.values()).flatMap(from ->
                Arrays.stream(ShipmentStatus.values()).map(to ->
                        Arguments.of(from, to, expected.getOrDefault(from, List.of()))));
    }

    @ParameterizedTest
    @MethodSource("transitions")
    void discoveryMatchesExecutionForEveryStatePair(ShipmentStatus from, ShipmentStatus to,
                                                     List<ShipmentStatus> expected) {
        var shipment = new Shipment(ID, USED_QUOTE, OPTION, SHIPPED, from);
        assertThat(shipment.allowedTransitions()).isEqualTo(expected);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> shipment.allowedTransitions().add(to));
        if (expected.contains(to)) {
            assertThat(shipment.transitionTo(to)).isEqualTo(new Shipment(ID, USED_QUOTE, OPTION, SHIPPED, to));
        } else {
            assertThatExceptionOfType(InvalidShipmentTransitionException.class)
                    .isThrownBy(() -> shipment.transitionTo(to))
                    .satisfies(error -> {
                        assertThat(error.current()).isEqualTo(from);
                        assertThat(error.target()).isEqualTo(to);
                    });
        }
        assertThat(shipment.status()).isEqualTo(from);
        assertThat(shipment.allowedTransitions()).isEqualTo(expected);
    }

    private static ShippingQuote quote(List<ShippingOption> options, boolean used) {
        var parcel = new ShippingPackage(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);
        return new ShippingQuote(QUOTE_ID, new PostalCode("40020000"), new PostalCode("40140000"),
                ShippingZone.LOCAL, parcel, options, QUOTED, used);
    }
}
