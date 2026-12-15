package br.com.yuriserrano.shippingmanager.api;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.hateoas.MediaTypes.*;
import static org.springframework.http.MediaType.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LifecycleApiTest extends ApiFixtures {

    @Test
    void exposesOnlyLegalTransitionsAndKeepsEqualTimestampHistoryInCommitOrder() throws Exception {
        var shipment = newShipment();
        String self = shipment.at("/_links/self/href").asString();
        String tracking = self + "/tracking";
        clearInvocations(provider);
        var expected = new ArrayList<>(List.of("CREATED"));
        JsonNode current = body(mvc.perform(get(self).accept(HAL_FORMS_JSON)).andExpect(status().isOk()));
        for (String target : List.of("DISPATCHED", "IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED")) {
            var form = current.at("/_templates/default");
            assertThat(form.path("method").asString()).isEqualTo("PATCH");
            assertThat(form.path("target").asString()).isEqualTo(self + "/status");
            assertThat(form.path("contentType").asString()).isEqualTo("application/json");
            assertThat(form.get("properties").size()).isOne();
            var field = form.at("/properties/0");
            assertThat(field.get("name").asString()).isEqualTo("status");
            assertThat(field.path("required").asBoolean()).isTrue();
            List<String> choices = expected.size() == 1 ? List.of(target, "CANCELLED") : List.of(target);
            assertThat(field.at("/options/inline").toString()).isEqualTo(json.writeValueAsString(choices));
            current = body(mvc.perform(patch(self + "/status").contentType(APPLICATION_JSON).accept(HAL_FORMS_JSON)
                            .content("{\"status\":\"" + target + "\"}"))
                    .andExpect(status().isOk()).andExpect(content().contentType(HAL_FORMS_JSON))
                    .andExpect(jsonPath("$.status").value(target)).andExpect(jsonPath("$._links['" + REL + "tracking'].href").value(tracking)));
            expected.add(target);
            mvc.perform(patch(self + "/status").contentType(APPLICATION_JSON).content("{\"status\":\"" + target + "\"}"))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
            mvc.perform(get(tracking).accept(HAL_FORMS_JSON))
                    .andExpect(status().isOk()).andExpect(content().contentType(HAL_FORMS_JSON))
                    .andExpect(jsonPath("$.shipmentId").value(shipment.get("id").asString()))
                    .andExpect(jsonPath("$.events[*].status", equalTo(expected)))
                    .andExpect(jsonPath("$.events[*].occurredAt", equalTo(java.util.Collections.nCopies(expected.size(), NOW.toString()))))
                    .andExpect(jsonPath("$._links.self.href").value(tracking))
                    .andExpect(jsonPath("$._links['" + REL + "shipment'].href").value(self))
                    .andExpect(jsonPath("$._templates.default.method").value("GET"))
                    .andExpect(content().string(not(containsString("eventOrder"))))
                    .andExpect(content().string(not(containsString("event_order"))));
        }
        assertThat(current.at("/_templates/default/method").asString()).isEqualTo("GET");
        verifyTerminal(self, "DELIVERED");
        verifyNoInteractions(provider);
    }

    @Test
    void cancellationInvalidatesDispatchAndNeverReleasesTheQuote() throws Exception {
        var shipment = newShipment();
        String self = shipment.at("/_links/self/href").asString();
        mvc.perform(patch(self + "/status").contentType(APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk()).andExpect(content().contentType(HAL_JSON))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        verifyTerminal(self, "CANCELLED");
        mvc.perform(patch(self + "/status").contentType(APPLICATION_JSON).content("{\"status\":\"DISPATCHED\"}"))
                .andExpect(status().isConflict());
        mvc.perform(get(self + "/tracking")).andExpect(jsonPath("$.events[*].status", equalTo(List.of("CREATED", "CANCELLED"))));
        mvc.perform(get(shipment.get("_links").get(REL + "quote").get("href").asString()).accept(HAL_FORMS_JSON))
                .andExpect(jsonPath("$.used").value(true)).andExpect(jsonPath("$._templates.default.method").value("GET"))
                .andExpect(jsonPath("$._links['" + REL + "create-shipment']").doesNotExist());
        create(shipment.get("quoteId").asString(), "STANDARD").andExpect(status().isConflict());
    }

    private void verifyTerminal(String self, String state) throws Exception {
        mvc.perform(get(self).accept(HAL_FORMS_JSON)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(state)).andExpect(jsonPath("$._templates.default.method").value("GET"))
                .andExpect(jsonPath("$._links['" + REL + "change-status']").doesNotExist())
                .andExpect(jsonPath("$._links['" + REL + "quote'].href").exists())
                .andExpect(jsonPath("$._links['" + REL + "tracking'].href").value(self + "/tracking"));
    }

    @Test
    void rejectsInvalidPatchesAndKeepsTrackingReadOnly() throws Exception {
        String self = newShipment().at("/_links/self/href").asString();
        String path = self + "/status";
        for (String invalid : List.of("{}", "{\"status\":null}", "{\"status\":1}", "{\"status\":\"INVALID\"}",
                "{\"status\":\"CANCELLED\",\"price\":3}", "{\"status\":\"CANCELLED\",\"status\":\"DISPATCHED\"}")) {
            mvc.perform(patch(path).contentType(APPLICATION_JSON).content(invalid)).andExpect(status().isBadRequest());
        }
        mvc.perform(patch(path).contentType("application/merge-patch+json").content("{}"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(header().string("Accept-Patch", "application/json"));
        mvc.perform(post(self + "/tracking")).andExpect(status().isMethodNotAllowed());
        mvc.perform(get(self + "/tracking")).andExpect(jsonPath("$.events[*].status", equalTo(List.of("CREATED"))));
        String missing = "/api/v1/shipments/" + UUID.randomUUID();
        mvc.perform(get(missing + "/tracking")).andExpect(status().isNotFound());
        mvc.perform(patch(missing + "/status").contentType(APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void treatsAnInconsistentHistoryAsInternalAndRollsBack() throws Exception {
        var shipment = newShipment();
        String id = shipment.get("id").asString();
        String self = shipment.at("/_links/self/href").asString();
        String update = "update tracking_event set status = ? where shipment_id = ?";
        jdbc.update(update, "CANCELLED", id);
        try {
            mvc.perform(patch(self + "/status").contentType(APPLICATION_JSON).content("{\"status\":\"DISPATCHED\"}"))
                    .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                    .andExpect(content().string(not(containsString("INCONSISTENT_HISTORY"))));
            mvc.perform(get(self)).andExpect(jsonPath("$.status").value("CREATED"));
            mvc.perform(get(self + "/tracking")).andExpect(jsonPath("$.events.length()").value(1));
        } finally {
            jdbc.update(update, "CREATED", id);
        }
    }
}
