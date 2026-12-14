package br.com.yuriserrano.shippingmanager.integration.viacep;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.stream.Stream;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;
import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason;
import br.com.yuriserrano.shippingmanager.application.PostalCodeProvider;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;
import org.apache.hc.client5.http.ConnectTimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ViaCepAdapterTest {
    private static final PostalCode CEP = new PostalCode("01001000");
    private static final String FIELDS = """
            "cep":"01001-000","localidade":"São Paulo","uf":"SP","ibge":"3550308"
            """;
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://example.invalid");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PostalCodeProvider provider = new ViaCepAdapter(builder.build(), new JsonMapper());

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"erro\":false", ",\"erro\":\"false\"",
            ",\"logradouro\":\"Praça da Sé\",\"bairro\":\"\",\"extra\":{\"key\":[1,2]}"})
    void retrievesOnlyTheRequiredLocationFields(String extra) {
        respond(json("{" + FIELDS + extra + "}"));
        assertThat(provider.lookup(CEP))
                .isEqualTo(new PostalCodeLocation(CEP, "São Paulo", BrazilianState.SP, "3550308"));
    }

    @Test
    void classifiesTwoIndependentProviderResults() {
        respond(json("{" + FIELDS + "}"));
        server.expect(requestTo("https://example.invalid/ws/13010000/json/"))
                .andRespond(json("""
                        {"cep":"13010-000","localidade":"Campinas","uf":"SP","ibge":"3509502"}
                        """));

        var origin = provider.lookup(CEP);
        var destination = provider.lookup(new PostalCode("13010000"));
        assertThat(ShippingZone.between(origin, destination)).isEqualTo(ShippingZone.REGIONAL);
    }

    @Test
    void acceptsTheReturnedCanonicalValueAsWell() {
        respond(json("{" + FIELDS.replace("01001-000", "01001000") + "}"));
        assertThat(provider.lookup(CEP).postalCode()).isEqualTo(CEP);
    }

    @Test
    void rejectsInvalidInputWithoutSendingAnyRequest() {
        assertThatNullPointerException().isThrownBy(() -> provider.lookup(null));
        assertThatIllegalArgumentException().isThrownBy(() -> provider.lookup(new PostalCode("01001-000")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "\"true\""})
    void recognizesNonexistentCodesBeforeAttemptingLocationMapping(String marker) {
        expectFailure(json("{\"erro\":" + marker + "}"), NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "1", "\"TRUE\"", "\" false \"", "\"yes\"", "\"\"", "{}", "[]"})
    void refusesAmbiguousMarkersEvenWithCompleteLocationData(String marker) {
        expectFailure(json("{" + FIELDS + ",\"erro\":" + marker + "}"), MALFORMED_RESPONSE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cep", "localidade", "uf", "ibge"})
    void requiresEveryLocationField(String field) {
        expectFailure(json("{" + FIELDS.replace(field, "ignored") + "}"), INVALID_LOCATION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"01001-000\"", "\"São Paulo\"", "\"SP\"", "\"3550308\""})
    void refusesNullFields(String value) {
        expectFailure(json("{" + FIELDS.replace(value, "null") + "}"), INVALID_LOCATION);
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            cep, "01001001"
            cep, "010-01000"
            cep, "01001--000"
            cep, "0100100A"
            cep, 1001000
            localidade, "  "
            localidade, false
            uf, ""
            uf, "  "
            uf, "ZZ"
            uf, "sp"
            uf, "PR"
            ibge, "350000"
            ibge, "35503a8"
            ibge, 3550308
            ibge, "4106902"
            """)
    void rejectsInvalidOrInconsistentData(String field, String literal) {
        String fields = FIELDS.replace(field, "ignored");
        expectFailure(json("{" + fields + ",\"" + field + "\":" + literal + "}"), INVALID_LOCATION);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null", "[]", "\"text\"", "{\"erro\":true,\"erro\":false}", "{}{}"})
    void rejectsMalformedAmbiguousOrNonObjectJson(String body) {
        expectFailure(json(body), MALFORMED_RESPONSE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsEmptyResponses(String body) {
        expectFailure(json(body), EMPTY_RESPONSE);
    }

    @Test
    void rejectsNoContent() {
        expectFailure(withStatus(HttpStatusCode.valueOf(204)), EMPTY_RESPONSE);
    }

    @Test
    void detectsAnEmptyBodyWithoutHeaders() {
        expectFailure(withSuccess(), EMPTY_RESPONSE);
    }

    @Test
    void requiresJsonContentTypeForNonemptyResponses() {
        expectFailure(withSuccess().body("{" + FIELDS + "}"), UNEXPECTED_RESPONSE);
    }

    @Test
    void rejectsUnexpectedMediaTypes() {
        expectFailure(withSuccess("{" + FIELDS + "}", MediaType.TEXT_HTML), UNEXPECTED_RESPONSE);
    }

    @ParameterizedTest
    @ValueSource(ints = {201, 301, 400, 401, 403, 404, 422})
    void unexpectedStatusesCannotOverrideValidatedInput(int status) {
        expectFailure(withStatus(HttpStatusCode.valueOf(status)).body("{\"erro\":true}"), UNEXPECTED_RESPONSE);
    }

    @ParameterizedTest
    @ValueSource(ints = {408, 429, 500, 502, 503, 504})
    void recognizesTemporaryUnavailability(int status) {
        expectFailure(withStatus(HttpStatusCode.valueOf(status)), UNAVAILABLE);
    }

    static Stream<Arguments> transportFailures() {
        return Stream.of(
                Arguments.of(new ConnectException("refused"), CONNECTION_FAILED),
                Arguments.of(new ConnectTimeoutException("connecting"), CONNECTION_TIMEOUT),
                Arguments.of(new SocketTimeoutException("reading"), RESPONSE_TIMEOUT));
    }

    @ParameterizedTest
    @MethodSource("transportFailures")
    void preservesTransportCauses(IOException cause, Reason reason) {
        var failure = expectFailure(withException(cause), reason);
        assertThat(failure).hasRootCause(cause).hasMessageNotContaining(cause.getMessage());
    }

    private static ResponseCreator json(String body) {
        return withSuccess(body, MediaType.APPLICATION_JSON);
    }

    private void respond(ResponseCreator response) {
        server.expect(requestTo("https://example.invalid/ws/01001000/json/"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.ACCEPT, "application/json"))
                .andRespond(response);
    }

    private PostalCodeLookupException expectFailure(ResponseCreator response, Reason reason) {
        respond(response);
        var failure = assertThrows(PostalCodeLookupException.class, () -> provider.lookup(CEP));
        assertThat(failure.reason()).isEqualTo(reason);
        return failure;
    }
}
