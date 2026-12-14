package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ExpressShippingStrategyTest {

    private final ShippingStrategy express = new ExpressShippingStrategy();

    @ParameterizedTest
    @CsvSource({
            "9.9, 60, 10, 10, 69.50",
            "9.99999999999999999999, 10, 60, 10, 70.00",
            "10.000, 10, 10, 60.0, 70.00",
            "1, 60, 50, 20, 70.00",
            "1, 20, 20, 30.000000000000000000000000000000000001, 30.50",
            "2.000, 20, 20, 30, 30.00"
    })
    void pricesEligiblePackagesAtInclusiveLimits(BigDecimal actual, BigDecimal length,
            BigDecimal width, BigDecimal height, BigDecimal price) {
        var parcel = new ShippingPackage(actual, length, width, height);

        assertThat(express.supports(parcel)).isTrue();
        assertThat(express.calculate(parcel, ShippingZone.LOCAL).price()).isEqualTo(price);
    }

    @ParameterizedTest
    @CsvSource({
            "10.00000000000000000001, 10, 10, 10",
            "10.1, 10, 10, 10",
            "1, 60, 50, 20.00000000000000000001",
            "1, 40, 40, 40",
            "1, 60.00000000000000000001, 10, 10",
            "1, 10, 60.00000000000000000001, 10",
            "1, 10, 10, 60.00000000000000000001",
            "1, 100, 99, 1",
            "30, 10, 10, 10",
            "1, 60, 60, 50"
    })
    void rejectsOnlyExpressEvenWhenCalledDirectly(BigDecimal actual, BigDecimal length,
            BigDecimal width, BigDecimal height) {
        var parcel = new ShippingPackage(actual, length, width, height);

        assertThat(express.supports(parcel)).isFalse();
        assertThatIllegalArgumentException().isThrownBy(() -> express.calculate(parcel, ShippingZone.LOCAL));
        assertThat(new EconomyShippingStrategy().supports(parcel)).isTrue();
        assertThat(new StandardShippingStrategy().supports(parcel)).isTrue();
    }
}
