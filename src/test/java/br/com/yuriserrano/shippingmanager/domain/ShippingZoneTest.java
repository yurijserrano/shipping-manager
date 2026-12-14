package br.com.yuriserrano.shippingmanager.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static br.com.yuriserrano.shippingmanager.domain.BrazilianState.SP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShippingZoneTest {
    private static final PostalCodeLocation SAO_PAULO =
            new PostalCodeLocation(new PostalCode("01001000"), "São Paulo", SP, "3550308");

    @ParameterizedTest
    @CsvSource({
            "01001000, São Paulo, SP, 3550308, LOCAL",
            "01310100, São Paulo, SP, 3550308, LOCAL",
            "01310100, Sao Paulo, SP, 3550308, LOCAL",
            "13010000, Campinas, SP, 3509502, REGIONAL",
            "80010000, Curitiba, PR, 4106902, NATIONAL"
    })
    void classifiesBothDirections(String cep, String municipality, BrazilianState state,
                                 String ibge, ShippingZone expected) {
        var other = new PostalCodeLocation(new PostalCode(cep), municipality, state, ibge);
        assertThat(ShippingZone.between(SAO_PAULO, other)).isEqualTo(expected);
        assertThat(ShippingZone.between(other, SAO_PAULO)).isEqualTo(expected);
    }

    @Test
    void identicalLabelsCannotOverrideDistinctMunicipalityIdentifiers() {
        var first = new PostalCodeLocation(new PostalCode("01001000"), "Same label", SP, "3550308");
        var second = new PostalCodeLocation(new PostalCode("13010000"), "Same label", SP, "3509502");
        assertThat(ShippingZone.between(first, second)).isEqualTo(ShippingZone.REGIONAL);
    }

    @Test
    void requiresBothLocations() {
        assertThatNullPointerException().isThrownBy(() -> ShippingZone.between(null, SAO_PAULO));
        assertThatNullPointerException().isThrownBy(() -> ShippingZone.between(SAO_PAULO, null));
    }
}
