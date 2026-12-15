package br.com.yuriserrano.shippingmanager.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static br.com.yuriserrano.shippingmanager.api.ApiFixtures.REL;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class DiscoveryTest {

    @Autowired
    MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"*/*", MediaTypes.HAL_JSON_VALUE, MediaTypes.HAL_FORMS_JSON_VALUE})
    void negotiatesDiscoveryAndCatalog(String accept) throws Exception {
        String expected = accept.equals("*/*") ? MediaTypes.HAL_JSON_VALUE : accept;
        mvc.perform(get("/api/v1").accept(accept).header("Host", "invalid.example")
                        .header("Forwarded", "host=invalid.example").header("X-Forwarded-Prefix", "/invalid"))
                .andExpect(status().isOk()).andExpect(content().contentType(expected))
                .andExpect(header().string("Vary", containsString("Accept")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$._links.self.href").value("/api/v1"))
                .andExpect(jsonPath("$._links['" + REL + "shipping-methods'].href").value("/api/v1/shipping-methods"));
        mvc.perform(get("/api/v1/shipping-methods").accept(accept))
                .andExpect(status().isOk()).andExpect(content().contentType(expected))
                .andExpect(jsonPath("$.methods").value(org.hamcrest.Matchers.contains("ECONOMY", "STANDARD", "EXPRESS")))
                .andExpect(jsonPath("$._links.self.href").value("/api/v1/shipping-methods"))
                .andExpect(jsonPath("$._links.up.href").value("/api/v1"))
                .andExpect(expected.equals(MediaTypes.HAL_FORMS_JSON_VALUE)
                        ? jsonPath("$._templates.default.method").value("GET")
                        : jsonPath("$._templates").doesNotExist());
    }

    @Test
    void defaultsToHalAndKeepsContextPath() throws Exception {
        mvc.perform(get("/local/api/v1").contextPath("/local"))
                .andExpect(content().contentType(MediaTypes.HAL_JSON))
                .andExpect(jsonPath("$._links.self.href").value("/local/api/v1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/json", "application/xml"})
    void doesNotForceAnUnacceptableResponse(String accept) throws Exception {
        mvc.perform(get("/api/v1").accept(accept))
                .andExpect(status().isNotAcceptable()).andExpect(content().string(""));
    }

    @Test
    void honorsQualityAndExplicitExclusionsEvenAlongsideAWildcard() throws Exception {
        mvc.perform(get("/api/v1").header("Accept", "application/hal+json;q=0, */*;q=0.5"))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaTypes.HAL_FORMS_JSON));
        mvc.perform(get("/api/v1").header("Accept", "application/hal+json;q=0.9, application/prs.hal-forms+json;q=0.1"))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaTypes.HAL_JSON));
        mvc.perform(get("/api/v1").header("Accept", "application/hal+json;q=0, application/problem+json"))
                .andExpect(status().isNotAcceptable()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(406));
        mvc.perform(put("/api/v1").header("Accept", "application/problem+json;q=0, */*"))
                .andExpect(status().isMethodNotAllowed()).andExpect(content().string(""));
    }

    @Test
    void preservesAllowAndSerializesASafeProblem() throws Exception {
        mvc.perform(put("/api/v1"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.type").value("urn:shipping-manager:problem:METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.title").isNotEmpty()).andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1"));
    }
}
