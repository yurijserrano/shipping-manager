package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShippingPriceTest {
    private final ShippingStrategy economy = new EconomyShippingStrategy();
    private final ShippingStrategy standard = new StandardShippingStrategy();
    private final ShippingStrategy express = new ExpressShippingStrategy();

    @ParameterizedTest
    @CsvSource({
            "LOCAL,    13.00, 3, 19.50, 2, 32.50, 1",
            "REGIONAL, 18.00, 5, 27.50, 3, 44.50, 2",
            "NATIONAL, 25.00, 8, 37.50, 5, 57.50, 3"
    })
    void quotesTwoAndAHalfKilograms(ShippingZone zone, BigDecimal economyPrice, int economyDays,
                                    BigDecimal standardPrice, int standardDays,
                                    BigDecimal expressPrice, int expressDays) {
        var parcel = new ShippingPackage(new BigDecimal("2.50"), BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);
        assertOption(economy.calculate(parcel, zone), ShippingMethod.ECONOMY, economyPrice, economyDays);
        assertOption(standard.calculate(parcel, zone), ShippingMethod.STANDARD, standardPrice, standardDays);
        assertOption(express.calculate(parcel, zone), ShippingMethod.EXPRESS, expressPrice, expressDays);
    }

    @ParameterizedTest
    @CsvSource({
            "2.5000, 10, 10, 10, 13.00, 19.50",
            "2.50000000000000000001, 10, 10, 10, 13.20, 19.80",
            "1, 20, 20, 30.000000000000000000000000000000000001, 12.20, 18.30",
            "2, 20, 20, 30, 12.00, 18.00",
            "30.00, 100, 99, 1, 68.00, 102.00",
            "1, 60, 60, 50, 68.00, 102.00"
    })
    void usesTheChargeableWeightAcrossTheFullPackageRange(BigDecimal actual, BigDecimal length,
            BigDecimal width, BigDecimal height, BigDecimal economyPrice, BigDecimal standardPrice) {
        var parcel = new ShippingPackage(actual, length, width, height);
        assertThat(economy.supports(parcel)).isTrue();
        assertThat(standard.supports(parcel)).isTrue();
        assertThat(economy.calculate(parcel, ShippingZone.LOCAL).price()).isEqualTo(economyPrice);
        assertThat(standard.calculate(parcel, ShippingZone.LOCAL).price()).isEqualTo(standardPrice);
    }

    @Test
    void requiresPackageAndZone() {
        var parcel = new ShippingPackage(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);
        for (ShippingStrategy strategy : List.of(economy, standard, express)) {
            assertThatNullPointerException().isThrownBy(() -> strategy.supports(null));
            assertThatNullPointerException().isThrownBy(() -> strategy.calculate(null, ShippingZone.LOCAL));
            assertThatNullPointerException().isThrownBy(() -> strategy.calculate(parcel, null));
        }
    }

    private static void assertOption(ShippingOption option, ShippingMethod method, BigDecimal price, int days) {
        assertThat(option.method()).isEqualTo(method);
        assertThat(option.price()).isEqualTo(price);
        assertThat(option.currency()).isEqualTo(Currency.getInstance("BRL"));
        assertThat(option.estimatedBusinessDays()).isEqualTo(days);
    }
}
