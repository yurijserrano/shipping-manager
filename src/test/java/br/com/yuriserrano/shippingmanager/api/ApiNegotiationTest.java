package br.com.yuriserrano.shippingmanager.api;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.context.request.ServletWebRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiNegotiationTest {

    private final ApiNegotiation negotiation = new ApiNegotiation();

    @ParameterizedTest
    @CsvSource({"/v3/api-docs,application/json", "/v3/api-docs.yaml,application/vnd.oai.openapi",
            "/v3/api-docs/swagger-config,application/json", "/swagger-ui.html,text/html",
            "/swagger-ui/index.html,text/html", "/swagger-ui/swagger-ui.css,text/css",
            "/swagger-ui/swagger-ui-bundle.js,text/javascript"})
    void letsMvcNegotiateDocumentationResources(String path, String accept) throws Exception {
        assertThat(negotiation.resolveMediaTypes(request(path, accept))).containsExactly(MediaType.parseMediaType(accept));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1", "/api/v1/quotes", "/api/v1/shipments", "/v3/api-docs-other", "/swagger-ui-other"})
    void keepsTheExceptionLimitedToDocumentation(String path) {
        assertThatThrownBy(() -> negotiation.resolveMediaTypes(request(path, "application/json")))
                .isInstanceOf(HttpMediaTypeNotAcceptableException.class);
    }

    private ServletWebRequest request(String path, String accept) {
        var request = new MockHttpServletRequest("GET", "/local" + path);
        request.setContextPath("/local");
        request.addHeader("Accept", accept);
        return new ServletWebRequest(request);
    }
}
