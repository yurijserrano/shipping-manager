package br.com.yuriserrano.shippingmanager.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class PostalCodeTest {

    @Test
    void preservesLeadingZeros() {
        assertThat(new PostalCode("01001000").digits()).isEqualTo("01001000");
    }

    @Test
    void requiresDigits() {
        assertThatNullPointerException().isThrownBy(() -> new PostalCode(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "        ", "0100100", "010010000", "01001-000", " 01001000", "01001O00"})
    void rejectsNonCanonicalValues(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new PostalCode(value));
    }
}
