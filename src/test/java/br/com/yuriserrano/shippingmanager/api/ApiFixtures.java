package br.com.yuriserrano.shippingmanager.api;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import br.com.yuriserrano.shippingmanager.application.PostalCodeProvider;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiFixtures {

    static final String REL = "https://github.com/yurijserrano/shipping-manager#rel-";
    static final Instant NOW = Instant.parse("2026-01-01T00:00:00.123456789Z");
    static final PostalCode ORIGIN = new PostalCode("01001000");
    static final PostalCode DESTINATION = new PostalCode("13010000");
    static final String QUOTE = """
            {"origin":"01001000","destination":"13010000","actualWeightKg":2.41,
             "lengthCm":10,"widthCm":10,"heightCm":10}
            """;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @MockitoBean(enforceOverride = true) PostalCodeProvider provider;
    @MockitoBean(enforceOverride = true) Clock clock;

    @BeforeEach
    void controlTimeAndProvider() {
        when(clock.instant()).thenReturn(NOW);
        when(provider.lookup(ORIGIN)).thenReturn(new PostalCodeLocation(ORIGIN, "São Paulo", BrazilianState.SP, "3550308"));
        when(provider.lookup(DESTINATION)).thenReturn(
                new PostalCodeLocation(DESTINATION, "Campinas", BrazilianState.SP, "3509502"));
    }

    JsonNode body(ResultActions result) {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    static void assertReadOnly(JsonNode resource) {
        assertThat(resource.get("_templates").propertyNames()).containsExactly("default");
        var form = resource.at("/_templates/default");
        assertThat(form.propertyNames()).containsExactlyInAnyOrder("method", "target", "properties");
        assertThat(form.get("method").asString()).isEqualTo("GET");
        assertThat(form.get("target")).isEqualTo(resource.at("/_links/self/href"));
        assertThat(form.get("properties").isArray()).isTrue();
        assertThat(form.get("properties").size()).isZero();
        assertThat(resource.get("_links").propertyNames()).doesNotContain(REL + "change-status", REL + "create-shipment");
    }

    JsonNode register(String weight) throws Exception {
        return body(mvc.perform(post("/api/v1/quotes").contentType(APPLICATION_JSON).accept(HAL_FORMS_JSON)
                .content(QUOTE.replace("2.41", weight))).andExpect(status().isCreated()));
    }

    int quoteCount() {
        return jdbc.queryForObject("select count(*) from shipping_quote", Integer.class);
    }

    ResultActions create(String id, String method) throws Exception {
        return mvc.perform(post("/api/v1/shipments").contentType(APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("quoteId", id, "method", method))));
    }

    JsonNode newShipment() throws Exception {
        return body(create(register("2.41").get("id").asString(), "STANDARD").andExpect(status().isCreated()));
    }
}
