package br.com.yuriserrano.shippingmanager.integration.viacep;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.Objects;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;
import br.com.yuriserrano.shippingmanager.application.PostalCodeProvider;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import org.apache.hc.client5.http.ConnectTimeoutException;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.JacksonIOException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.*;

final class ViaCepAdapter implements PostalCodeProvider {
    private final RestClient client;
    private final ObjectReader reader;

    ViaCepAdapter(RestClient client, JsonMapper mapper) {
        this.client = client;
        this.reader = mapper.reader()
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    @Override
    public PostalCodeLocation lookup(PostalCode postalCode) {
        Objects.requireNonNull(postalCode, "postalCode");
        try {
            return client.get()
                    .uri("/ws/{cep}/json/", postalCode.digits())
                    .accept(MediaType.APPLICATION_JSON)
                    .exchange((request, response) -> readResponse(response).locationFor(postalCode));
        } catch (ResourceAccessException | JacksonIOException failure) {
            throw transportFailure(failure);
        } catch (JacksonException | InvalidMediaTypeException failure) {
            throw new PostalCodeLookupException(MALFORMED_RESPONSE, failure);
        }
    }

    private ViaCepResponse readResponse(ClientHttpResponse response) throws IOException {
        var statusCode = response.getStatusCode();
        int status = statusCode.value();
        if (status == 408 || status == 429 || statusCode.is5xxServerError()) {
            throw new PostalCodeLookupException(UNAVAILABLE);
        }
        if (status == 204 || (status == 200 && response.getHeaders().getContentLength() == 0)) {
            throw new PostalCodeLookupException(EMPTY_RESPONSE);
        }
        if (status != 200) {
            throw new PostalCodeLookupException(UNEXPECTED_RESPONSE);
        }
        MediaType type = response.getHeaders().getContentType();
        if (type == null && response.getBody().read() == -1) {
            throw new PostalCodeLookupException(EMPTY_RESPONSE);
        }
        if (type == null || !MediaType.APPLICATION_JSON.includes(type)) {
            throw new PostalCodeLookupException(UNEXPECTED_RESPONSE);
        }
        JsonNode body = reader.readTree(response.getBody());
        if (body == null || body.isMissingNode()) {
            throw new PostalCodeLookupException(EMPTY_RESPONSE);
        }
        return new ViaCepResponse(body);
    }

    private static PostalCodeLookupException transportFailure(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectTimeoutException) {
                return new PostalCodeLookupException(CONNECTION_TIMEOUT, failure);
            }
            if (cause instanceof SocketTimeoutException) {
                return new PostalCodeLookupException(RESPONSE_TIMEOUT, failure);
            }
        }
        return new PostalCodeLookupException(CONNECTION_FAILED, failure);
    }
}
