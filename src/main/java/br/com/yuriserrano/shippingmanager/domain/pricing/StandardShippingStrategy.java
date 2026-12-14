package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

public final class StandardShippingStrategy implements ShippingStrategy {
    private static final ShippingRate RATE = new ShippingRate(
            ShippingMethod.STANDARD, new BigDecimal("12.00"), new BigDecimal("3.00"));

    @Override
    public ShippingMethod method() {
        return RATE.method();
    }

    @Override
    public ShippingOption calculate(ShippingPackage parcel, ShippingZone zone) {
        BigDecimal weight = parcel.chargeableWeightKg();
        return switch (zone) {
            case LOCAL -> RATE.option(weight, BigDecimal.ZERO, 2);
            case REGIONAL -> RATE.option(weight, BigDecimal.valueOf(8), 3);
            case NATIONAL -> RATE.option(weight, BigDecimal.valueOf(18), 5);
        };
    }
}
