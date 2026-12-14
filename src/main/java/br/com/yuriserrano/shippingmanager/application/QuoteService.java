package br.com.yuriserrano.shippingmanager.application;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;
import br.com.yuriserrano.shippingmanager.domain.pricing.ShippingStrategies;

public final class QuoteService {

    private final PostalCodeProvider provider;
    private final ShippingStrategies strategies;
    private final Clock clock;

    public QuoteService(PostalCodeProvider provider, ShippingStrategies strategies, Clock clock) {
        this.provider = Objects.requireNonNull(provider, "provider");
        this.strategies = Objects.requireNonNull(strategies, "strategies");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Starts the validity period after both locations and all eligible prices are available.
     * @throws PostalCodeLookupException if either location cannot be resolved
     */
    public ShippingQuote createQuote(PostalCode origin, PostalCode destination, ShippingPackage parcel) {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(parcel, "parcel");

        PostalCodeLocation from = resolve(origin);
        PostalCodeLocation to = origin.equals(destination) ? from : resolve(destination);
        ShippingZone zone = ShippingZone.between(from, to);
        var options = strategies.calculate(parcel, zone);
        return new ShippingQuote(UUID.randomUUID(), origin, destination, zone, parcel, options, clock.instant(), false);
    }

    private PostalCodeLocation resolve(PostalCode code) {
        PostalCodeLocation location = provider.lookup(code);
        if (location == null || !code.equals(location.postalCode())) {
            throw new PostalCodeLookupException(PostalCodeLookupException.Reason.INVALID_LOCATION);
        }
        return location;
    }
}
