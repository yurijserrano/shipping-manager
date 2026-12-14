package br.com.yuriserrano.shippingmanager.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

public record ShippingPackage(
        BigDecimal actualWeightKg,
        BigDecimal lengthCm,
        BigDecimal widthCm,
        BigDecimal heightCm
) {
    private static final BigDecimal MAX_WEIGHT_KG = BigDecimal.valueOf(30);
    private static final BigDecimal MAX_DIMENSION_CM = BigDecimal.valueOf(100);
    private static final BigDecimal MAX_DIMENSION_SUM_CM = BigDecimal.valueOf(200);
    private static final BigDecimal VOLUMETRIC_DIVISOR_CM3_PER_KG = BigDecimal.valueOf(6000);
    private static final BigDecimal MAX_VOLUME_CM3 = MAX_WEIGHT_KG.multiply(VOLUMETRIC_DIVISOR_CM3_PER_KG);

    public ShippingPackage {
        Objects.requireNonNull(actualWeightKg, "actualWeightKg");
        if (actualWeightKg.signum() <= 0 || actualWeightKg.compareTo(MAX_WEIGHT_KG) > 0) {
            throw new IllegalArgumentException("Actual weight must be positive and at most 30 kg");
        }
        actualWeightKg = actualWeightKg.stripTrailingZeros();
        lengthCm = dimension(lengthCm, "lengthCm");
        widthCm = dimension(widthCm, "widthCm");
        heightCm = dimension(heightCm, "heightCm");
        if (lengthCm.add(widthCm).add(heightCm).compareTo(MAX_DIMENSION_SUM_CM) > 0) {
            throw new IllegalArgumentException("Dimensions must total at most 200 cm");
        }
        if (volumeCm3(lengthCm, widthCm, heightCm).compareTo(MAX_VOLUME_CM3) > 0) {
            throw new IllegalArgumentException("Chargeable weight must not exceed 30 kg");
        }
    }

    private static BigDecimal dimension(BigDecimal value, String name) {
        Objects.requireNonNull(value, name);
        if (value.compareTo(BigDecimal.ONE) < 0 || value.compareTo(MAX_DIMENSION_CM) > 0) {
            throw new IllegalArgumentException(name + " must be between 1 and 100 cm");
        }
        return value.stripTrailingZeros();
    }

    private static BigDecimal volumeCm3(BigDecimal length, BigDecimal width, BigDecimal height) {
        return length.multiply(width).multiply(height);
    }

    /** The caller chooses how to represent repeating decimals. This result never feeds billing. */
    public BigDecimal volumetricWeightKg(MathContext precision) {
        return volumeCm3(lengthCm, widthCm, heightCm).divide(VOLUMETRIC_DIVISOR_CM3_PER_KG, precision);
    }

    /** Compare both weights in equivalent cubic centimeters, then round up once to 0.1 kg. */
    public BigDecimal chargeableWeightKg() {
        BigDecimal actualVolumeEquivalent = actualWeightKg.multiply(VOLUMETRIC_DIVISOR_CM3_PER_KG);
        return actualVolumeEquivalent.max(volumeCm3(lengthCm, widthCm, heightCm))
                .divide(VOLUMETRIC_DIVISOR_CM3_PER_KG, 1, RoundingMode.CEILING);
    }
}
