package br.com.yuriserrano.shippingmanager.integration.viacep;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import tools.jackson.databind.JsonNode;

import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.INVALID_LOCATION;
import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.MALFORMED_RESPONSE;
import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.NOT_FOUND;

/** Read the provider's fields without coercing numeric identifiers or ambiguous error flags. */
record ViaCepResponse(JsonNode body) {

    PostalCodeLocation locationFor(PostalCode requested) {
        if (!body.isObject()) {
            throw new PostalCodeLookupException(MALFORMED_RESPONSE);
        }
        if (hasError()) {
            throw new PostalCodeLookupException(NOT_FOUND);
        }

        String cep = text("cep");
        if (cep.length() == 9 && cep.charAt(5) == '-') {
            cep = cep.substring(0, 5) + cep.substring(6);
        }
        try {
            PostalCode returned = new PostalCode(cep);
            if (!returned.equals(requested)) {
                throw new PostalCodeLookupException(INVALID_LOCATION);
            }
            return new PostalCodeLocation(returned, text("localidade"), BrazilianState.valueOf(text("uf")), text("ibge"));
        } catch (IllegalArgumentException invalidField) {
            throw new PostalCodeLookupException(INVALID_LOCATION, invalidField);
        }
    }

    private String text(String field) {
        JsonNode value = body.path(field);
        if (!value.isString()) {
            throw new PostalCodeLookupException(INVALID_LOCATION);
        }
        return value.stringValue();
    }

    private boolean hasError() {
        JsonNode marker = body.path("erro");
        if (marker.isMissingNode()) {
            return false;
        }
        if (marker.isBoolean()) {
            return marker.booleanValue();
        }
        if (marker.isString()) {
            return switch (marker.stringValue()) {
                case "true" -> true;
                case "false" -> false;
                default -> throw new PostalCodeLookupException(MALFORMED_RESPONSE);
            };
        }
        throw new PostalCodeLookupException(MALFORMED_RESPONSE);
    }
}
