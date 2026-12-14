package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

public final class ExpressShippingStrategy implements ShippingStrategy {

    private static final ShippingRate RATE = new ShippingRate(
            ShippingMethod.EXPRESS, new BigDecimal("20.00"), new BigDecimal("5.00"));
    private static final BigDecimal MAX_WEIGHT_KG = BigDecimal.TEN;
    private static final BigDecimal MAX_DIMENSION_CM = BigDecimal.valueOf(60);

    @Override
    public ShippingMethod method() {
        return RATE.method();
    }

    @Override
    public boolean supports(ShippingPackage parcel) {
        return parcel.chargeableWeightKg().compareTo(MAX_WEIGHT_KG) <= 0
                && parcel.lengthCm().compareTo(MAX_DIMENSION_CM) <= 0
                && parcel.widthCm().compareTo(MAX_DIMENSION_CM) <= 0
                && parcel.heightCm().compareTo(MAX_DIMENSION_CM) <= 0;
    }

    @Override
    public ShippingOption calculate(ShippingPackage parcel, ShippingZone zone) {
        if (!supports(parcel)) {
            throw new IllegalArgumentException("Package exceeds EXPRESS weight or dimension limits");
        }
        BigDecimal weight = parcel.chargeableWeightKg();
        return switch (zone) {
            case LOCAL -> RATE.option(weight, BigDecimal.ZERO, 1);
            case REGIONAL -> RATE.option(weight, BigDecimal.valueOf(12), 2);
            case NATIONAL -> RATE.option(weight, BigDecimal.valueOf(25), 3);
        };
    }
}
