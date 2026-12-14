package br.com.yuriserrano.shippingmanager.domain.pricing;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class ShippingStrategiesTest {

    private final List<ShippingStrategy> policies = List.of(
            new ExpressShippingStrategy(), new StandardShippingStrategy(), new EconomyShippingStrategy());
    private final ShippingPackage parcel = new ShippingPackage(
            BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);

    @Test
    void usesCatalogOrderRegardlessOfInputOrderAndLaterListChanges() {
        var registrations = new ArrayList<>(policies);
        var strategies = new ShippingStrategies(registrations);
        registrations.clear();

        var options = strategies.calculate(parcel, ShippingZone.REGIONAL);

        assertThat(options).extracting(ShippingOption::method)
                .containsExactly(ShippingMethod.ECONOMY, ShippingMethod.STANDARD, ShippingMethod.EXPRESS);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(options::clear);
    }

    @Test
    void filtersBeforeCalculatingAndKeepsEligibilityLocalToEachCall() {
        var strategies = new ShippingStrategies(policies);
        var large = new ShippingPackage(BigDecimal.ONE, BigDecimal.valueOf(61), BigDecimal.TEN, BigDecimal.TEN);

        assertThat(strategies.calculate(large, ShippingZone.NATIONAL)).containsExactly(
                new ShippingOption(ShippingMethod.ECONOMY, new BigDecimal("22.20"), 8),
                new ShippingOption(ShippingMethod.STANDARD, new BigDecimal("33.30"), 5));
        assertThat(strategies.calculate(parcel, ShippingZone.LOCAL)).hasSize(3);
    }

    @ParameterizedTest
    @EnumSource(ShippingMethod.class)
    void rejectsEachMissingMethod(ShippingMethod missing) {
        var incomplete = policies.stream().filter(strategy -> strategy.method() != missing).toList();

        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingStrategies(incomplete))
                .withMessageContaining(missing.name());
    }

    @Test
    void rejectsDuplicateMethodsEvenWhenInstancesDiffer() {
        var duplicate = new ArrayList<>(policies);
        duplicate.add(new EconomyShippingStrategy());

        assertThatIllegalArgumentException().isThrownBy(() -> new ShippingStrategies(duplicate))
                .withMessageContaining("ECONOMY");
    }

    @Test
    void usesTheRegisteredPolicyThroughItsContract() {
        var replacement = new ShippingOption(ShippingMethod.STANDARD, new BigDecimal("14.00"), 4);
        assertThat(withStandardOption(replacement).calculate(parcel, ShippingZone.LOCAL).get(1))
                .isEqualTo(replacement);
    }

    @Test
    void rejectsOptionsThatMisrepresentTheirRegisteredMethod() {
        var wrongMethod = new ShippingOption(ShippingMethod.EXPRESS, new BigDecimal("14.00"), 4);
        var strategies = withStandardOption(wrongMethod);

        assertThatIllegalStateException().isThrownBy(() -> strategies.calculate(parcel, ShippingZone.LOCAL))
                .withMessageContaining("STANDARD");
    }

    @Test
    void requiresBothCalculationInputs() {
        var strategies = new ShippingStrategies(policies);
        assertThatNullPointerException().isThrownBy(() -> strategies.calculate(null, ShippingZone.LOCAL));
        assertThatNullPointerException().isThrownBy(() -> strategies.calculate(parcel, null));
    }

    private static ShippingStrategies withStandardOption(ShippingOption option) {
        ShippingStrategy standard = new ShippingStrategy() {
            @Override
            public ShippingMethod method() {
                return ShippingMethod.STANDARD;
            }

            @Override
            public ShippingOption calculate(ShippingPackage parcel, ShippingZone zone) {
                return option;
            }
        };
        return new ShippingStrategies(List.of(new EconomyShippingStrategy(), standard, new ExpressShippingStrategy()));
    }
}
