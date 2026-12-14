package br.com.yuriserrano.shippingmanager.domain;

import java.util.Objects;

/** A Brazilian CEP in its canonical eight-digit form. Existence is checked separately. */
public record PostalCode(String digits) {

    public PostalCode {
        Objects.requireNonNull(digits, "digits");
        if (!digits.matches("[0-9]{8}")) {
            throw new IllegalArgumentException("A postal code must contain exactly eight digits");
        }
    }
}
