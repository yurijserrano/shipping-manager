package br.com.yuriserrano.shippingmanager.api;

import java.math.BigDecimal;

import jakarta.validation.constraints.NotNull;

import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;

/** A single package, with flat fields that can be submitted directly from HAL-FORMS. */
record QuoteRequest(@NotNull String origin, @NotNull String destination,
                    @NotNull BigDecimal actualWeightKg, @NotNull BigDecimal lengthCm,
                    @NotNull BigDecimal widthCm, @NotNull BigDecimal heightCm) implements ApiRequest {

    QuoteRequest {
        checkScale(actualWeightKg);
        checkScale(lengthCm);
        checkScale(widthCm);
        checkScale(heightCm);
    }

    // A short token such as 1e-999999999 can still trigger huge allocations during arithmetic.
    private static void checkScale(BigDecimal value) {
        if (value != null && Math.abs((long) value.scale()) > 2048) {
            throw new IllegalArgumentException("Measurement scale exceeds the HTTP resource limit");
        }
    }

    ShippingPackage parcel() {
        return new ShippingPackage(actualWeightKg, lengthCm, widthCm, heightCm);
    }
}
