package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.util.Objects;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

public interface ShippingStrategy {
    ShippingMethod method();

    /** A validated package is eligible unless the method imposes further restrictions. */
    default boolean supports(ShippingPackage parcel) {
        Objects.requireNonNull(parcel, "parcel");
        return true;
    }

    /**
     * @throws IllegalArgumentException if the package is ineligible for this method
     * @throws NullPointerException if the package or zone is missing
     */
    ShippingOption calculate(ShippingPackage parcel, ShippingZone zone);
}
