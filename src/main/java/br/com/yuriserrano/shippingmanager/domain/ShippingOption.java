package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/** The price and delivery estimate offered at quotation time. */
public record ShippingOption(ShippingMethod method, BigDecimal price, int estimatedBusinessDays) {
    private static final Currency BRL = Currency.getInstance("BRL");

    public ShippingOption {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(price, "price");
        if (price.signum() <= 0 || price.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Price must be a positive amount in whole centavos");
        }
        price = price.setScale(2, RoundingMode.UNNECESSARY);
        if (estimatedBusinessDays <= 0) {
            throw new IllegalArgumentException("Estimated business days must be positive");
        }
    }

    public Currency currency() {
        return BRL;
    }
}
