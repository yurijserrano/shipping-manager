package br.com.yuriserrano.shippingmanager.api;

import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Only conversions of client-supplied values belong inside this exception boundary. */
interface ApiRequest {

    static UUID id(String text) {
        return id(null, text);
    }

    static UUID id(String field, String text) {
        return parse(field, () -> {
            UUID id = UUID.fromString(text);
            if (!id.toString().equalsIgnoreCase(text)) {
                throw new IllegalArgumentException("Non-canonical UUID");
            }
            return id;
        });
    }

    static <T> T parse(Supplier<T> conversion) {
        return parse(null, conversion);
    }

    static <T> T parse(String field, Supplier<T> conversion) {
        try {
            return conversion.get();
        } catch (IllegalArgumentException invalid) {
            throw new InvalidInput(field);
        }
    }

    final class InvalidInput extends ResponseStatusException {
        final String field;

        InvalidInput(String field) {
            super(HttpStatus.BAD_REQUEST);
            this.field = field;
        }
    }
}
