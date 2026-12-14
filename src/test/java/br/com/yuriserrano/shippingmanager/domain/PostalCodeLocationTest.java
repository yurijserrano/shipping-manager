package br.com.yuriserrano.shippingmanager.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static br.com.yuriserrano.shippingmanager.domain.BrazilianState.SP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class PostalCodeLocationTest {
    private static final PostalCode CEP = new PostalCode("01001000");

    @Test
    void keepsIdentifiersAndAccentsIntact() {
        var location = new PostalCodeLocation(CEP, "São Paulo", SP, "3550308");
        assertThat(location.postalCode().digits()).isEqualTo("01001000");
        assertThat(location.municipalityName()).isEqualTo("São Paulo");
        assertThat(location.state()).isEqualTo(SP);
        assertThat(location.ibgeMunicipalityCode()).isEqualTo("3550308");
    }

    @Test
    void includesTheFederalDistrictAndDistinctStatePrefixes() {
        var capital = new PostalCodeLocation(new PostalCode("70040900"), "Brasília", BrazilianState.DF, "5300108");
        assertThat(capital.state()).isEqualTo(BrazilianState.DF);
        assertThat(BrazilianState.values()).hasSize(27).extracting(BrazilianState::ibgePrefix)
                .doesNotHaveDuplicates();
    }

    @Test
    void requiresAllGeographicalData() {
        assertThatNullPointerException().isThrownBy(() -> new PostalCodeLocation(null, "São Paulo", SP, "3550308"));
        assertThatNullPointerException().isThrownBy(() -> new PostalCodeLocation(CEP, null, SP, "3550308"));
        assertThatNullPointerException().isThrownBy(() -> new PostalCodeLocation(CEP, "São Paulo", null, "3550308"));
        assertThatNullPointerException().isThrownBy(() -> new PostalCodeLocation(CEP, "São Paulo", SP, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void rejectsBlankNames(String name) {
        assertThatIllegalArgumentException().isThrownBy(() -> new PostalCodeLocation(CEP, name, SP, "3550308"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "355030", "35503080", "355030A", "355030 ", "4106902"})
    void rejectsMalformedOrInconsistentMunicipalityCodes(String code) {
        assertThatIllegalArgumentException().isThrownBy(() -> new PostalCodeLocation(CEP, "São Paulo", SP, code));
    }
}
