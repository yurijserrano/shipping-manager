package br.com.yuriserrano.shippingmanager.api;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.web.server.ResponseStatusException;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.hateoas.MediaTypes.*;
import static org.springframework.http.MediaType.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class QuoteApiTest extends ApiFixtures {

    private static final String QUOTES = "/api/v1/quotes";

    @Test
    void advertisesAnExecutableFlatFormWithoutIntroducingGetQuotes() throws Exception {
        String template = "$._templates.default";
        mvc.perform(get("/api/v1").accept(HAL_FORMS_JSON))
                .andExpect(jsonPath(template + ".target").value(QUOTES))
                .andExpect(jsonPath(template + ".method").value("POST"))
                .andExpect(jsonPath(template + ".contentType").value("application/json"))
                .andExpect(jsonPath(template + ".properties[*].name").value(containsInAnyOrder(
                        "origin", "destination", "actualWeightKg", "lengthCm", "widthCm", "heightCm")))
                .andExpect(jsonPath(template + ".properties[?(@.required == true)]", hasSize(6)))
                .andExpect(jsonPath(template + ".properties[?(@.readOnly == true)]", empty()))
                .andExpect(jsonPath(template + ".properties[?(@.type == 'number')]", hasSize(4)));
        mvc.perform(get("/api/v1").accept(HAL_JSON))
                .andExpect(jsonPath("$._links['" + REL + "register-quote'].href").value(QUOTES))
                .andExpect(jsonPath("$._templates").doesNotExist());
        mvc.perform(get(QUOTES)).andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow", "POST"));
    }

    @Test
    void returnsAndRetrievesExactHistoricalSnapshot() throws Exception {
        var result = mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(QUOTE))
                .andExpect(status().isCreated()).andExpect(content().contentType(HAL_JSON))
                .andExpect(jsonPath("$.zone").value("REGIONAL")).andExpect(jsonPath("$.chargeableWeightKg").value(2.5))
                .andExpect(jsonPath("$.options[*].method").value(contains("ECONOMY", "STANDARD", "EXPRESS")))
                .andExpect(jsonPath("$.options[2].price").value(44.50)).andExpect(jsonPath("$.options[2].currency").value("BRL"))
                .andExpect(jsonPath("$.options[2].estimatedBusinessDays").value(2))
                .andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.expiresAt").value(NOW.plusSeconds(86400).toString()))
                .andExpect(jsonPath("$.used").value(false)).andExpect(jsonPath("$.available").value(true));
        String location = QUOTES + "/" + body(result).get("id").asString();
        result.andExpect(header().string("Location", location)).andExpect(jsonPath("$._links.self.href").value(location));
        clearInvocations(provider);
        var retrieved = mvc.perform(get(location)).andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"));
        assertThat(body(retrieved)).isEqualTo(body(result));
        verifyNoInteractions(provider);
    }

    @ParameterizedTest
    @CsvSource({"1.10000000000000000000000000000000000000000001,1.2", "1.1,1.1", "1.0999999999999999999,1.1",
            "1e-2048,0.2", "2.41e0,2.5"})
    void preservesExactInputThroughStorageAndBoundedOutput(String weight, String billed) throws Exception {
        var quote = register(weight);
        var retrieved = mvc.perform(get(quote.at("/_links/self/href").asString())).andExpect(status().isOk());
        var raw = retrieved.andReturn().getResponse().getContentAsString();
        var exact = new java.math.BigDecimal(weight).stripTrailingZeros();
        assertThat(raw).contains("\"actualWeightKg\":" + exact + ",", "\"chargeableWeightKg\":" + billed + ",")
                .hasSizeLessThan(2048);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "31", "null", "true", "\"2.41\"", "1e", "NaN", "1e-2049", "1e+2049",
            "1e-1000000", "1e+999999999", "1e-2147483648", "1e9999999999999999999"})
    void rejectsInvalidNumbersBeforeLookup(String token) throws Exception {
        reject(QUOTE.replace("2.41", token), 400);
    }

    @Test
    void validatesFlatTypesFieldsAndDomainValues() throws Exception {
        for (String invalid : new String[]{"{", "{}", "null", "[]", QUOTE + "{}", QUOTE.replace("01001000", "abc"),
                QUOTE.replace("\"13010000\"", "13010000"), QUOTE.replace("\"13010000\"", "null"),
                QUOTE.replace("heightCm", "fee"), QUOTE.replace("{", "{\"origin\":\"01001000\","),
                QUOTE.replace("{", "{\"price\":1,"), QUOTE.replace(":10", ":60"),
                QUOTE.replace(":10", ":0.1"), QUOTE.replace("2.41", "[".repeat(30) + "1" + "]".repeat(30)),
                QUOTE.replace("2.41", "1." + "1".repeat(513))}) {
            reject(invalid, 400);
        }
        reject(QUOTE + " ".repeat(ApiRequestConverter.MAX_BYTES), 413);
    }

    @Test
    void reportsOnlySafeRequiredAndInvalidFieldsBeforeLookup() throws Exception {
        int before = quoteCount();
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content("{\"origin\":null}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.errors[*].field").value(contains("actualWeightKg", "destination", "heightCm",
                        "lengthCm", "origin", "widthCm")))
                .andExpect(jsonPath("$.errors[?(@.reason == 'required')]", hasSize(6)));
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(QUOTE.replace("01001000", "private-cep")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors", hasSize(1))).andExpect(jsonPath("$.errors[0].field").value("origin"))
                .andExpect(jsonPath("$.errors[0].reason").value("invalid"))
                .andExpect(content().string(not(containsString("private-cep"))))
                .andExpect(content().string(not(containsString("13010000"))));
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content("{}").accept(HAL_FORMS_JSON))
                .andExpect(status().isBadRequest()).andExpect(content().bytes(new byte[0]));
        assertThat(quoteCount()).isEqualTo(before);
        verifyNoInteractions(provider);
    }

    @Test
    void avoidsGuessingAFieldForUnreadableBodiesOrPackageConstraints() throws Exception {
        int before = quoteCount();
        for (String invalid : new String[]{"{", "{\"internal.path\":1}", QUOTE.replace("2.41", "true"),
                QUOTE.replace("2.41", "1e-2049")}) {
            mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_BODY"))
                    .andExpect(jsonPath("$.errors").doesNotExist())
                    .andExpect(content().string(not(containsString("internal.path"))));
        }
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(QUOTE.replace(":10", ":60")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors").doesNotExist());
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(" ".repeat(ApiRequestConverter.MAX_BYTES + 1)))
                .andExpect(status().is(413)).andExpect(jsonPath("$.code").value("CONTENT_TOO_LARGE"))
                .andExpect(jsonPath("$.errors").doesNotExist());
        assertThat(quoteCount()).isEqualTo(before);
        verifyNoInteractions(provider);
    }

    private void reject(String body, int status) throws Exception {
        int count = quoteCount();
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().is(status)).andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status)).andExpect(jsonPath("$.code").exists())
                .andExpect(jsonPath("$.instance").value(QUOTES));
        assertThat(quoteCount()).isEqualTo(count);
        verifyNoInteractions(provider);
    }

    @Test
    void countsActualBytesEvenWhenLengthIsAbsent() throws Exception {
        byte[] boundary = (QUOTE + " ".repeat(ApiRequestConverter.MAX_BYTES - QUOTE.length()))
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var converter = new ApiRequestConverter();
        assertThat(converter.read(QuoteRequest.class, new MockHttpInputMessage(boundary))).isInstanceOf(QuoteRequest.class);
        var oversized = new MockHttpInputMessage(java.util.Arrays.copyOf(boundary, boundary.length + 1));
        assertThat(oversized.getHeaders().getContentLength()).isEqualTo(-1);
        assertThatThrownBy(() -> converter.read(QuoteRequest.class, oversized))
                .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                        assertThat(error.getStatusCode().value()).isEqualTo(413));
    }

    @Test
    void handlesUnsupportedMediaBeforeMutationAndNegotiatesProblems() throws Exception {
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).header("Accept", "application/hal+json;q=0").content(QUOTE))
                .andExpect(status().isNotAcceptable()).andExpect(content().string(""));
        mvc.perform(post(QUOTES).contentType(MediaType.TEXT_PLAIN).content(QUOTE))
                .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.status").value(415));
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).accept(TEXT_PLAIN).content(QUOTE))
                .andExpect(status().isNotAcceptable()).andExpect(content().string(""));
        mvc.perform(get(QUOTES + "/1-2-3-4-5").accept(HAL_JSON, APPLICATION_PROBLEM_JSON))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(get(QUOTES + "/" + UUID.randomUUID()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("QUOTE_NOT_FOUND"));
        mvc.perform(get(QUOTES + "/" + UUID.randomUUID()).accept(HAL_JSON))
                .andExpect(status().isNotFound()).andExpect(content().string(""));
        verifyNoInteractions(provider);
    }

    @ParameterizedTest
    @CsvSource({"NOT_FOUND,422", "UNAVAILABLE,503", "CONNECTION_FAILED,503", "CONNECTION_TIMEOUT,503",
            "RESPONSE_TIMEOUT,503", "UNEXPECTED_RESPONSE,502", "EMPTY_RESPONSE,502", "MALFORMED_RESPONSE,502",
            "INVALID_LOCATION,502"})
    void distinguishesProviderFailuresWithoutPersistingOrLeakingDiagnostics(
            PostalCodeLookupException.Reason reason, int status) throws Exception {
        when(provider.lookup(DESTINATION)).thenThrow(
                new PostalCodeLookupException(reason, new IllegalStateException("private provider payload")));
        int before = quoteCount();
        mvc.perform(post(QUOTES).contentType(APPLICATION_JSON).content(QUOTE))
                .andExpect(status().is(status)).andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status)).andExpect(jsonPath("$.code").value("POSTAL_CODE_" + reason))
                .andExpect(content().string(not(containsString("private"))))
                .andExpect(content().string(not(containsString("Exception"))));
        assertThat(quoteCount()).isEqualTo(before);
    }
}
