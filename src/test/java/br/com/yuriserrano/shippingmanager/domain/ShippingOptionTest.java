package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.util.Currency;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static br.com.yuriserrano.shippingmanager.domain.ShippingMethod.STANDARD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShippingOptionTest {

    @Test
    void preservesPriceInBrlAndBusinessDays() {
        var option = new ShippingOption(STANDARD, new BigDecimal("15.000"), 1);
        assertThat(option.price()).isEqualTo(new BigDecimal("15.00"));
        assertThat(option.currency()).isEqualTo(Currency.getInstance("BRL"));
        assertThat(option.estimatedBusinessDays()).isOne();
        assertThat(option).isEqualTo(new ShippingOption(STANDARD, new BigDecimal("15"), 1));
        assertThat(option).isNotEqualTo(new ShippingOption(STANDARD, new BigDecimal("15.01"), 1));
    }

    @Test
    void requiresMethodAndPrice() {
        assertThatNullPointerException().isThrownBy(() -> new ShippingOption(null, BigDecimal.ONE, 2));
        assertThatNullPointerException().isThrownBy(() -> new ShippingOption(STANDARD, null, 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "0.00", "0.001", "12.999", "12.0000000000000000001"})
    void rejectsInvalidPricesWithoutRounding(BigDecimal price) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingOption(STANDARD, price, 2));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsNonPositiveEstimates(int days) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingOption(STANDARD, BigDecimal.ONE, days));
    }
}
