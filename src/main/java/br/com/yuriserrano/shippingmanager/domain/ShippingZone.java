package br.com.yuriserrano.shippingmanager.domain;

import java.util.Objects;

public enum ShippingZone {
    LOCAL,
    REGIONAL,
    NATIONAL;

    public static ShippingZone between(PostalCodeLocation origin, PostalCodeLocation destination) {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        if (origin.state() != destination.state()) {
            return NATIONAL;
        }
        return origin.ibgeMunicipalityCode().equals(destination.ibgeMunicipalityCode()) ? LOCAL : REGIONAL;
    }
}
