package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

public final class EconomyShippingStrategy implements ShippingStrategy {
    private static final ShippingRate RATE = new ShippingRate(
            ShippingMethod.ECONOMY, new BigDecimal("8.00"), new BigDecimal("2.00"));

    @Override
    public ShippingMethod method() {
        return RATE.method();
    }

    @Override
    public ShippingOption calculate(ShippingPackage parcel, ShippingZone zone) {
        BigDecimal weight = parcel.chargeableWeightKg();
        return switch (zone) {
            case LOCAL -> RATE.option(weight, BigDecimal.ZERO, 3);
            case REGIONAL -> RATE.option(weight, BigDecimal.valueOf(5), 5);
            case NATIONAL -> RATE.option(weight, BigDecimal.valueOf(12), 8);
        };
    }
}
