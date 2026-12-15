package br.com.yuriserrano.shippingmanager.api;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.hateoas.MediaTypes.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ShipmentApiTest extends ApiFixtures {

    @Test
    void onlyOffersContractedOptionsAndConsumesExactlyOnce() throws Exception {
        var quote = register("11");
        String id = quote.get("id").asString();
        String original = quote.at("/_links/self/href").asString();
        assertForm(quote, "ECONOMY", "STANDARD");
        clearInvocations(provider);
        create(id, "EXPRESS").andExpect(status().is(422)).andExpect(jsonPath("$.code").value("METHOD_UNAVAILABLE"));
        assertThat(jdbc.queryForObject("select count(*) from shipment where quote_id = ?", Integer.class, id)).isZero();
        assertForm(body(mvc.perform(get(original).accept(HAL_FORMS_JSON))), "ECONOMY", "STANDARD");

        var result = create(id, "STANDARD").andExpect(status().isCreated()).andExpect(content().contentType(HAL_JSON))
                .andExpect(jsonPath("$.quoteId").value(id)).andExpect(jsonPath("$.method").value("STANDARD"))
                .andExpect(jsonPath("$.currency").value("BRL")).andExpect(jsonPath("$.createdAt").value(NOW.toString()))
                .andExpect(jsonPath("$.status").value("CREATED")).andExpect(jsonPath("$._links['" + REL + "quote'].href").value(original))
                .andExpect(jsonPath("$._templates").doesNotExist());
        var shipment = body(result);
        assertThat(shipment.get("price")).isEqualTo(quote.at("/options/1/price"));
        assertThat(shipment.get("estimatedBusinessDays")).isEqualTo(quote.at("/options/1/estimatedBusinessDays"));
        String shipmentId = shipment.get("id").asString();
        String location = "/api/v1/shipments/" + shipmentId;
        result.andExpect(header().string("Location", location)).andExpect(jsonPath("$._links.self.href").value(location));
        assertThat(body(mvc.perform(get(location)).andExpect(status().isOk()))).isEqualTo(shipment);
        create(id, "STANDARD").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_ALREADY_USED"));
        assertThat(jdbc.queryForList("select status from tracking_event where shipment_id = ?", String.class, shipmentId))
                .containsExactly("CREATED");
        unavailable(original, true);
        verifyNoInteractions(provider);
    }

    @Test
    void stopsOfferingAtTheExactExpirationInstantAndRejectsStaleActions() throws Exception {
        var quote = register("1");
        String original = quote.at("/_links/self/href").asString();
        var expires = NOW.plusSeconds(86400);
        when(clock.instant()).thenReturn(expires.minusNanos(1));
        assertForm(body(mvc.perform(get(original).accept(HAL_FORMS_JSON))), "ECONOMY", "STANDARD", "EXPRESS");
        when(clock.instant()).thenReturn(expires);
        unavailable(original, false);
        create(quote.get("id").asString(), "STANDARD")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_EXPIRED"));
        when(clock.instant()).thenReturn(expires.plusNanos(1));
        unavailable(original, false);
    }

    private void unavailable(String href, boolean used) throws Exception {
        mvc.perform(get(href).accept(HAL_FORMS_JSON)).andExpect(status().isOk())
                .andExpect(content().contentType(HAL_FORMS_JSON))
                .andExpect(jsonPath("$.available").value(false)).andExpect(jsonPath("$.used").value(used))
                .andExpect(jsonPath("$._templates.default.method").value("GET"))
                .andExpect(jsonPath("$._templates.default.target").value(href))
                .andExpect(jsonPath("$._links['" + REL + "create-shipment']").doesNotExist());
    }

    private void assertForm(JsonNode quote, String... methods) {
        var form = quote.at("/_templates/default");
        assertThat(form.isObject()).as(quote.toString()).isTrue();
        assertThat(form.get("method").asString()).isEqualTo("POST");
        assertThat(form.get("target").asString()).isEqualTo("/api/v1/shipments");
        assertThat(form.get("contentType").asString()).isEqualTo("application/json");
        assertThat(form.get("properties").size()).isEqualTo(2);
        for (var property : form.get("properties")) {
            assertThat(property.path("required").asBoolean()).isTrue();
            switch (property.get("name").asString()) {
                case "quoteId" -> {
                    assertThat(property.get("value")).isEqualTo(quote.get("id"));
                    assertThat(property.path("readOnly").asBoolean()).isTrue();
                }
                case "method" -> assertThat(property.at("/options/inline").toString())
                        .isEqualTo(json.writeValueAsString(methods));
                default -> throw new AssertionError(property);
            }
        }
    }

    @Test
    void preventsClientOverridesAndValidatesIdentifiersAndMethods() throws Exception {
        String id = register("2").get("id").asString();
        for (String field : new String[]{"price", "id", "createdAt", "status", "estimatedBusinessDays", "tracking"}) {
            mvc.perform(post("/api/v1/shipments").contentType(APPLICATION_JSON)
                            .content("{\"quoteId\":\"" + id + "\",\"method\":\"ECONOMY\",\"" + field + "\":1}"))
                    .andExpect(status().isBadRequest());
        }
        create(id, "UNKNOWN").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[0].field").value("method"))
                .andExpect(jsonPath("$.errors[0].reason").value("invalid"))
                .andExpect(content().string(not(containsString("UNKNOWN"))));
        create("abcd", "ECONOMY").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("quoteId"))
                .andExpect(content().string(not(containsString("abcd"))));
        mvc.perform(patch("/api/v1/shipments/" + UUID.randomUUID() + "/status")
                        .contentType(APPLICATION_JSON).content("{\"status\":\"SECRET\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("status"))
                .andExpect(content().string(not(containsString("SECRET"))));
        create(UUID.randomUUID().toString(), "ECONOMY").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/shipments/invalid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/shipments/" + UUID.randomUUID()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SHIPMENT_NOT_FOUND"));
        assertThat(jdbc.queryForObject("select count(*) from shipment where quote_id = ?", Integer.class, id)).isZero();
    }

    @Test
    void masksClockRegressionAndUnexpectedInternalFailures() throws Exception {
        String id = register("2").get("id").asString();
        when(clock.instant()).thenReturn(NOW.minusNanos(1));
        create(id, "STANDARD").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("CLOCK_REGRESSION"))));
        when(clock.instant()).thenThrow(new IllegalArgumentException("SQL private detail"));
        create(id, "STANDARD").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500)).andExpect(content().string(not(containsString("SQL"))));
        assertThat(jdbc.queryForObject("select count(*) from shipment where quote_id = ?", Integer.class, id)).isZero();
    }
}
