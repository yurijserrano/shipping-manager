package br.com.yuriserrano.shippingmanager.domain;

import java.util.Objects;

public record PostalCodeLocation(
        PostalCode postalCode,
        String municipalityName,
        BrazilianState state,
        String ibgeMunicipalityCode
) {
    public PostalCodeLocation {
        Objects.requireNonNull(postalCode, "postalCode");
        Objects.requireNonNull(municipalityName, "municipalityName");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(ibgeMunicipalityCode, "ibgeMunicipalityCode");

        if (municipalityName.isBlank()) {
            throw new IllegalArgumentException("Municipality name must not be blank");
        }
        if (!ibgeMunicipalityCode.matches("[0-9]{7}") || !ibgeMunicipalityCode.startsWith(state.ibgePrefix())) {
            throw new IllegalArgumentException("Expected a seven-digit IBGE municipality code for the given state");
        }
    }
}
