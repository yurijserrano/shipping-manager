package br.com.yuriserrano.shippingmanager.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HypermediaWorkflowTest extends ApiFixtures {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void discoversAndExecutesTheEntireWorkflow(boolean cancel) throws Exception {
        var root = read("/api/v1");
        var catalog = read(href(root, "shipping-methods"));
        assertReadOnly(catalog);
        assertThat(strings(catalog.get("methods"))).contains("STANDARD");

        var quote = submit(root, "register-quote", json.readTree(QUOTE), 201);
        var stored = read(href(quote, "self"));
        assertThat(stored).isEqualTo(quote);
        clearInvocations(provider);
        var shipment = submit(stored, "create-shipment", json.readTree("{\"method\":\"STANDARD\"}"), 201);
        assertThat(shipment.get("quoteId")).isEqualTo(stored.get("id"));
        assertThat(href(shipment, "collection")).isEqualTo(href(root, "shipments"));
        var current = read(href(shipment, "self"));
        var history = new ArrayList<>(List.of("CREATED"));

        // Choose a branch once. Follow the single advertised successor until only a GET remains.
        while (current.at("/_templates/default/method").asString().equals("PATCH")) {
            assertThat(history.size()).isLessThan(6);
            var options = strings(current.at("/_templates/default/properties/0/options/inline"));
            if (history.size() > 1) {
                assertThat(options).hasSize(1);
            }
            String next = cancel ? "CANCELLED" : options.stream().filter(s -> !s.equals("CANCELLED"))
                    .findFirst().orElseThrow();
            current = submit(current, "change-status", json.valueToTree(Map.of("status", next)), 200);
            assertThat(current.get("status").asString()).isEqualTo(next);
            history.add(next);
        }
        assertThat(current.get("status").asString()).isEqualTo(cancel ? "CANCELLED" : "DELIVERED");
        assertReadOnly(current);
        assertReadOnly(read(href(current, "self")));
        assertReadOnly(read(href(current, "quote")));
        var page = read(href(current, "collection") + "?status=" + current.get("status").asString() + "&size=1");
        assertReadOnly(page);
        assertThat(read(page.at("/_templates/default/target").asString())).isEqualTo(page);
        assertReadOnly(page.at("/_embedded/shipments/0"));
        var tracking = read(href(current, "tracking"));
        assertReadOnly(tracking);
        assertThat(href(tracking, "shipment")).isEqualTo(href(shipment, "self"));
        assertThat(tracking.get("events").values().stream().map(event -> event.get("status").asString()).toList())
                .isEqualTo(history);
        assertThat(history).hasSize(cancel ? 2 : 5);
        verifyNoInteractions(provider);
    }

    @Test
    void followsAnExpiredQuoteWithoutOfferingCreation() throws Exception {
        var quote = submit(read("/api/v1"), "register-quote", json.readTree(QUOTE), 201);
        when(clock.instant()).thenReturn(NOW.plusSeconds(86400));
        var expired = read(href(quote, "self"));
        assertThat(expired.get("available").asBoolean()).isFalse();
        assertReadOnly(expired);
    }

    static void assertReadOnly(JsonNode resource) {
        assertThat(resource.get("_templates").propertyNames()).containsExactly("default");
        var form = resource.at("/_templates/default");
        assertThat(form.propertyNames()).containsExactlyInAnyOrder("method", "target", "properties");
        assertThat(form.get("method").asString()).isEqualTo("GET");
        assertThat(form.get("target")).isEqualTo(resource.at("/_links/self/href"));
        assertThat(form.get("properties").isArray()).isTrue();
        assertThat(form.get("properties").size()).isZero();
        assertThat(resource.get("_links").propertyNames()).doesNotContain("change-status", "create-shipment");
    }

    private JsonNode submit(JsonNode resource, String relation, JsonNode input, int expected) throws Exception {
        assertThat(resource.get("_templates").propertyNames()).containsExactly("default");
        var form = resource.at("/_templates/default");
        assertThat(form.get("method").asString()).isEqualTo(expected == 201 ? "POST" : "PATCH");
        String target = form.get("target").asString();
        assertThat(target).isEqualTo(href(resource, relation));
        var payload = new LinkedHashMap<String, JsonNode>();
        for (var property : form.get("properties")) {
            String name = property.get("name").asString();
            assertThat(property.get("required").asBoolean()).isTrue();
            boolean fixed = property.has("readOnly") && property.get("readOnly").asBoolean();
            var value = fixed ? property.get("value") : input.get(name);
            assertThat(value).as(name).isNotNull();
            assertThat(property.get("type").asString()).isEqualTo(value.isNumber() ? "number" : "text");
            if (property.has("options")) {
                assertThat(strings(property.at("/options/inline"))).contains(value.asString());
            }
            assertThat(payload.put(name, value)).isNull();
        }
        var method = HttpMethod.valueOf(form.get("method").asString());
        var result = mvc.perform(request(method, target).contentType(form.get("contentType").asString())
                        .content(json.writeValueAsBytes(payload)).accept(HAL_FORMS_JSON))
                .andExpect(status().is(expected)).andExpect(content().contentType(HAL_FORMS_JSON))
                .andExpect(header().string("Cache-Control", "no-store"));
        var response = body(result);
        if (expected == 201) {
            result.andExpect(header().string("Location", href(response, "self")));
        }
        return response;
    }

    private JsonNode read(String href) throws Exception {
        var result = mvc.perform(get(href).accept(HAL_FORMS_JSON))
                .andExpect(status().isOk()).andExpect(content().contentType(HAL_FORMS_JSON));
        assertThat(result.andReturn().getRequest().getSession(false)).isNull();
        return body(result);
    }

    private String href(JsonNode resource, String relation) {
        return resource.get("_links").get(relation).get("href").asString();
    }

    private List<String> strings(JsonNode values) {
        return values.values().stream().map(JsonNode::asString).toList();
    }
}
