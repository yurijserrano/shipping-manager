package br.com.yuriserrano.shippingmanager.api;

import java.io.IOException;

import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;

/** Inbound-only limits for the flat API commands. Never changes the outbound provider's mapper. */
@Component
final class ApiRequestConverter extends AbstractHttpMessageConverter<ApiRequest> {

    static final int MAX_BYTES = 64 * 1024;
    private final JsonMapper reader;

    ApiRequestConverter() {
        super(MediaType.APPLICATION_JSON);
        var limits = StreamReadConstraints.builder().maxNestingDepth(4).maxNumberLength(512)
                .maxStringLength(1024).maxNameLength(128).build();
        var factory = JsonFactory.builder().streamReadConstraints(limits)
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
        reader = JsonMapper.builder(factory)
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .withCoercionConfig(String.class, config -> config
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .build();
    }

    @Override
    protected boolean supports(Class<?> type) {
        return ApiRequest.class.isAssignableFrom(type);
    }

    @Override
    protected ApiRequest readInternal(Class<? extends ApiRequest> type, HttpInputMessage input) throws IOException {
        byte[] body = input.getBody().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE);
        }
        try {
            return reader.readValue(body, type);
        } catch (JacksonException invalid) {
            throw new HttpMessageNotReadableException("Invalid request body", input);
        }
    }

    @Override
    public boolean canWrite(Class<?> type, MediaType mediaType) {
        return false;
    }

    @Override
    protected void writeInternal(ApiRequest command, HttpOutputMessage output) {
        throw new UnsupportedOperationException();
    }
}
