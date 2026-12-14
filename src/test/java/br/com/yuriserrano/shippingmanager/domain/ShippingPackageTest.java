package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.math.MathContext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static java.math.BigDecimal.ONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShippingPackageTest {

    @Test
    void requiresEveryMeasurement() {
        assertThatNullPointerException().isThrownBy(() -> new ShippingPackage(null, ONE, ONE, ONE));
        assertThatNullPointerException().isThrownBy(() -> new ShippingPackage(ONE, null, ONE, ONE));
        assertThatNullPointerException().isThrownBy(() -> new ShippingPackage(ONE, ONE, null, ONE));
        assertThatNullPointerException().isThrownBy(() -> new ShippingPackage(ONE, ONE, ONE, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.1", "0.00", "30.00000000000000000001"})
    void rejectsInvalidActualWeight(BigDecimal weight) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingPackage(weight, ONE, ONE, ONE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "0.999999999999", "100.000000000001"})
    void checksEachDimensionIndependently(BigDecimal invalid) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingPackage(ONE, invalid, ONE, ONE));
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingPackage(ONE, ONE, invalid, ONE));
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingPackage(ONE, ONE, ONE, invalid));
    }

    @Test
    void acceptsInclusiveLimitsEvenWhenExpressWouldBeUnavailable() {
        var parcel = parcel("30.00", "100.0", "99", "1.0");
        assertThat(parcel.chargeableWeightKg()).isEqualByComparingTo("30.0");
    }

    @Test
    void rejectsExcessDimensionSumEvenWithLowVolume() {
        assertThatIllegalArgumentException().isThrownBy(() -> parcel("1", "100", "99", "1.000000000001"));
    }

    @Test
    void comparesMeasurementsByValueRegardlessOfScale() {
        var parcel = parcel("1.0", "10", "2.00", "3.000");
        assertThat(parcel).isEqualTo(parcel("1.00", "10.00", "2", "3"))
                .hasSameHashCodeAs(parcel("1", "10", "2", "3"));
        assertThat(parcel).isNotEqualTo(parcel("1.01", "10", "2", "3"));
    }

    @ParameterizedTest
    @CsvSource({
            "0.0000000000000000001, 1, 1, 1, 0.1",
            "1.0999999999999999999, 1, 1, 1, 1.1",
            "1.1000, 1, 1, 1, 1.1",
            "1.1000000000000000001, 1, 1, 1, 1.2",
            "2, 20, 20, 30, 2.0",
            "2.01, 20, 20, 30, 2.1",
            "0.1, 20, 20, 29.9999999999999999999, 2.0",
            "0.1, 20, 20, 30, 2.0",
            "0.1, 20, 20, 30.0000000000000000001, 2.1",
            "1, 60, 60, 49.9999999, 30.0",
            "1, 60, 60, 50.00, 30.0"
    })
    void roundsTheLargerWeightUpOnlyOnce(String actual, String length, String width, String height,
                                         String expected) {
        assertThat(parcel(actual, length, width, height).chargeableWeightKg())
                .isEqualTo(new BigDecimal(expected));
    }

    @Test
    void calculatesVolumetricWeightIndependentlyOfActualWeight() {
        var parcel = parcel("5", "12.5", "20", "30");
        assertThat(parcel.volumetricWeightKg(MathContext.UNLIMITED)).isEqualByComparingTo("1.25");
        assertThat(parcel.chargeableWeightKg()).isEqualByComparingTo("5");
    }

    @Test
    void repeatingQuotientJustAboveBoundaryCannotRoundDownForBilling() {
        var parcel = parcel("1", "20", "20", "30.000000000000000000000000000000000001");
        assertThat(parcel.volumetricWeightKg(MathContext.DECIMAL128)).isEqualByComparingTo("2");
        assertThat(parcel.chargeableWeightKg()).isEqualByComparingTo("2.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"50.000000000000000000000000000000000001", "60"})
    void rejectsExcessVolumetricWeightEvenWhenDimensionsFit(BigDecimal height) {
        var side = BigDecimal.valueOf(60);
        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingPackage(ONE, side, side, height));
    }

    private static ShippingPackage parcel(String weight, String length, String width, String height) {
        return new ShippingPackage(new BigDecimal(weight), new BigDecimal(length),
                new BigDecimal(width), new BigDecimal(height));
    }
}
