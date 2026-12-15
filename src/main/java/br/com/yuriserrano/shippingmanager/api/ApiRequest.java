package br.com.yuriserrano.shippingmanager.api;

import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Only conversions of client-supplied values belong inside this exception boundary. */
interface ApiRequest {

    static UUID id(String text) {
        UUID id = parse(() -> UUID.fromString(text));
        if (!id.toString().equalsIgnoreCase(text)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return id;
    }

    static <T> T parse(Supplier<T> conversion) {
        try {
            return conversion.get();
        } catch (IllegalArgumentException invalid) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
