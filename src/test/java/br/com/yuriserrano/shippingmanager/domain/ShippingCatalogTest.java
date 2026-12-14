package br.com.yuriserrano.shippingmanager.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ShippingCatalogTest {

    @Test
    void supportsExactlyTheApprovedMethods() {
        assertThat(ShippingMethod.values()).extracting(Enum::name)
                .containsExactlyInAnyOrder("ECONOMY", "STANDARD", "EXPRESS");
    }

    @Test
    void supportsExactlyTheApprovedZones() {
        assertThat(ShippingZone.values()).extracting(Enum::name)
                .containsExactlyInAnyOrder("LOCAL", "REGIONAL", "NATIONAL");
    }
}
