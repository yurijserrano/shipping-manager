package br.com.yuriserrano.shippingmanager.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

final class PersistenceFixtures {

    static final Instant CREATED = Instant.parse("2026-12-31T23:59:59.123456789Z");
    static final ShippingPackage PARCEL = parcel("1.1000000000000000001", "10", "10", "10");
    static final ShippingOption ECONOMY = new ShippingOption(ShippingMethod.ECONOMY, new BigDecimal("11.23"), 9);
    static final ShippingOption STANDARD = new ShippingOption(ShippingMethod.STANDARD, new BigDecimal("17.89"), 6);
    static final ShippingOption EXPRESS = new ShippingOption(ShippingMethod.EXPRESS, new BigDecimal("35.50"), 4);

    private PersistenceFixtures() {
    }

    static ShippingPackage parcel(String weight, String length, String width, String height) {
        return new ShippingPackage(new BigDecimal(weight), new BigDecimal(length),
                new BigDecimal(width), new BigDecimal(height));
    }

    static ShippingQuote quote() {
        return quote(PARCEL, List.of(ECONOMY, STANDARD, EXPRESS));
    }

    static ShippingQuote quote(ShippingPackage parcel, List<ShippingOption> options) {
        return new ShippingQuote(UUID.randomUUID(), new PostalCode("01001000"), new PostalCode("01310100"),
                ShippingZone.LOCAL, parcel, options, CREATED, false);
    }

    static ShippingQuote consumed(ShippingQuote quote) {
        return new ShippingQuote(quote.id(), quote.origin(), quote.destination(), quote.zone(),
                quote.shippingPackage(), quote.options(), quote.createdAt(), true);
    }
}
