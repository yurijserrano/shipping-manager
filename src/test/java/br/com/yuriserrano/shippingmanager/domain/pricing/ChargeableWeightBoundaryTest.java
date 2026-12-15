package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;

import static br.com.yuriserrano.shippingmanager.domain.ShippingZone.NATIONAL;
import static java.math.BigDecimal.ONE;
import static java.math.BigDecimal.TEN;
import static java.math.BigDecimal.ZERO;
import static java.math.BigDecimal.valueOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ChargeableWeightBoundaryTest {

    private static final BigDecimal EPSILON = ONE.scaleByPowerOfTen(-40);
    private static final List<BigDecimal> OFFSETS = List.of(EPSILON.negate(), ZERO, EPSILON);
    private final ExpressShippingStrategy express = new ExpressShippingStrategy();

    @Test
    void crossesEveryActualWeightTenthWithNegligibleVolume() {
        for (int k = 1; k <= 300; k++) {
            for (var delta : OFFSETS) {
                check(k, delta, valueOf(k, 1).add(delta), ONE, ONE, ONE);
            }
        }
    }

    @Test
    void crossesEveryVolumetricTenthOnEachAxis() {
        // A boundary of k tenths needs 600*k cm³. Both constructions keep the sum below 200 cm
        // and every side below 60 cm throughout the EXPRESS weight range.
        for (int k = 1; k <= 300; k++) {
            var a = valueOf(k <= 30 ? 20 : 40);
            var b = valueOf(k <= 30 ? 20 : 50);
            var side = valueOf(k * (k <= 30 ? 15 : 3), 1);
            for (var delta : OFFSETS) {
                var c = side.add(delta);
                var actual = valueOf(1, 2);
                check(k, delta, actual, a, b, c);
                check(k, delta, actual, c, a, b);
                check(k, delta, actual, b, c, a);
            }
        }
    }

    private void check(int k, BigDecimal delta, BigDecimal weight, BigDecimal length, BigDecimal width,
                       BigDecimal height) {
        // By construction only a positive offset advances to the next integer tenth.
        int tenths = delta.signum() > 0 ? k + 1 : k;
        String context = "boundary=" + k + "/10, kg=" + weight + ", cm=" + length + " x " + width + " x " + height;
        if (tenths > 300) {
            assertThatIllegalArgumentException().as(context)
                    .isThrownBy(() -> new ShippingPackage(weight, length, width, height));
            return;
        }
        ShippingPackage parcel;
        try {
            parcel = new ShippingPackage(weight, length, width, height);
        } catch (IllegalArgumentException rejected) {
            throw new AssertionError(context + " expected valid at " + tenths + "/10 kg", rejected);
        }
        assertThat(parcel.chargeableWeightKg()).as(context).isEqualTo(valueOf(tenths, 1));
        assertThat(express.supports(parcel)).as("EXPRESS %s", context).isEqualTo(tenths <= 100);
    }

    @Test
    void checksTheExpressSideLimitIndependentlyOfWeight() {
        for (var delta : OFFSETS) {
            var side = valueOf(60).add(delta);
            for (var parcel : List.of(new ShippingPackage(ONE, side, ONE, ONE),
                    new ShippingPackage(ONE, ONE, side, ONE), new ShippingPackage(ONE, ONE, ONE, side))) {
                assertThat(express.supports(parcel)).as("EXPRESS 60 cm: %s", parcel).isEqualTo(delta.signum() <= 0);
            }
        }
    }

    @Test
    void preservesExactMaximumEligibleNationalPrices() {
        var heavy = new ShippingPackage(valueOf(30), ONE, ONE, ONE);
        var expressLimit = new ShippingPackage(TEN, ONE, ONE, ONE);
        assertThat(new EconomyShippingStrategy().calculate(heavy, NATIONAL).price())
                .as("ECONOMY NATIONAL 30 kg").isEqualTo(new BigDecimal("80.00"));
        assertThat(new StandardShippingStrategy().calculate(heavy, NATIONAL).price())
                .as("STANDARD NATIONAL 30 kg").isEqualTo(new BigDecimal("120.00"));
        assertThat(express.calculate(expressLimit, NATIONAL).price())
                .as("EXPRESS NATIONAL 10 kg").isEqualTo(new BigDecimal("95.00"));
    }
}
