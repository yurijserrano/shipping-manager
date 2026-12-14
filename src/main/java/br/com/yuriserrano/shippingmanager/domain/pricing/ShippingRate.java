package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;

record ShippingRate(ShippingMethod method, BigDecimal baseRate, BigDecimal ratePerKg) {

    ShippingOption option(BigDecimal chargeableWeightKg, BigDecimal surcharge, int businessDays) {
        BigDecimal price = baseRate.add(chargeableWeightKg.multiply(ratePerKg)).add(surcharge);
        return new ShippingOption(method, price, businessDays);
    }
}
