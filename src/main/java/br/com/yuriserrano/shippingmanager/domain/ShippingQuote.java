package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Immutable quote snapshot. Usage is independent of the shipment's later status. */
public record ShippingQuote(
        UUID id,
        PostalCode origin,
        PostalCode destination,
        ShippingZone zone,
        ShippingPackage shippingPackage,
        List<ShippingOption> options,
        Instant createdAt,
        boolean used
) {
    private static final Duration VALIDITY = Duration.ofHours(24);

    public ShippingQuote {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(shippingPackage, "shippingPackage");
        Objects.requireNonNull(createdAt, "createdAt");
        if (createdAt.isAfter(Instant.MAX.minus(VALIDITY))) {
            throw new IllegalArgumentException("Quote expiration is outside the supported time range");
        }

        options = List.copyOf(options);
        if (options.isEmpty()) {
            throw new IllegalArgumentException("A quote requires at least one shipping option");
        }
        var methods = EnumSet.noneOf(ShippingMethod.class);
        for (var option : options) {
            if (!methods.add(option.method())) {
                throw new IllegalArgumentException("Duplicate shipping method " + option.method());
            }
        }
    }

    public Instant expiresAt() {
        return createdAt.plus(VALIDITY);
    }

    public boolean isExpiredAt(Instant instant) {
        return !instant.isBefore(expiresAt());
    }

    /** Includes the creation instant and excludes the expiration instant, regardless of use. */
    public boolean isWithinValidityPeriod(Instant instant) {
        return !instant.isBefore(createdAt) && !isExpiredAt(instant);
    }

    /** Evaluates this snapshot without reserving or consuming the quote. */
    public boolean canCreateShipmentAt(Instant instant) {
        return isWithinValidityPeriod(instant) && !used;
    }

    /** Represents the quote on a shipment. Only a committed shipment establishes usage. */
    public ShippingQuote asConsumed() {
        return new ShippingQuote(id, origin, destination, zone, shippingPackage, options, createdAt, true);
    }

    public BigDecimal chargeableWeightKg() {
        return shippingPackage.chargeableWeightKg();
    }

    public Optional<ShippingOption> optionFor(ShippingMethod method) {
        Objects.requireNonNull(method, "method");
        return options.stream().filter(option -> option.method() == method).findFirst();
    }
}
