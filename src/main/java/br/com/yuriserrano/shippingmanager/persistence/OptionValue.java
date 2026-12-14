package br.com.yuriserrano.shippingmanager.persistence;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;

@Embeddable
record OptionValue(String method, @Column(precision = 100000, scale = 2) BigDecimal priceBrl,
                   int estimatedBusinessDays) {

    OptionValue(ShippingOption option) {
        this(option.method().name(), option.price(), option.estimatedBusinessDays());
    }

    ShippingOption snapshot() {
        return new ShippingOption(ShippingMethod.valueOf(method), priceBrl, estimatedBusinessDays);
    }
}
