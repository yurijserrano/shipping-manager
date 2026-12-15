package br.com.yuriserrano.shippingmanager.api;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.JsonNode;

import static br.com.yuriserrano.shippingmanager.api.HypermediaWorkflowTest.assertReadOnly;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.hateoas.MediaTypes.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class ShipmentPageTest extends ApiFixtures {

    private static final String COLLECTION = "/api/v1/shipments";

    @Test
    void followsFilteredLinksAcrossTiesAndBoundaries() throws Exception {
        var root = body(mvc.perform(get("/api/v1")));
        String collection = root.at("/_links/shipments/href").asString();
        assertThat(collection).isEqualTo(COLLECTION);
        mvc.perform(get(collection)).andExpect(status().isOk()).andExpect(content().contentType(HAL_JSON))
                .andExpect(jsonPath("$.page.size").value(20)).andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalPages").value(0)).andExpect(jsonPath("$.page.totalElements").value(0))
                .andExpect(jsonPath("$._embedded.shipments").isEmpty()).andExpect(jsonPath("$._links.next").doesNotExist())
                .andExpect(jsonPath("$._links.prev").doesNotExist());

        assertReadOnly(body(mvc.perform(get(collection).accept(HAL_FORMS_JSON))));

        var cancelled = newShipment();
        assertThat(cancelled.at("/_links/collection/href").asString()).isEqualTo(collection);
        mvc.perform(patch(cancelled.at("/_links/self/href").asString() + "/status").contentType(APPLICATION_JSON)
                .content("{\"status\":\"CANCELLED\"}")).andExpect(status().isOk());
        var ids = new ArrayList<String>();
        for (int i = 0; i < 5; i++) {
            ids.add(newShipment().get("id").asString());
        }
        ids.sort(String::compareTo);
        when(clock.instant()).thenReturn(NOW.plusNanos(1));
        String latest = newShipment().get("id").asString();
        ids.addFirst(latest);
        clearInvocations(provider);

        mvc.perform(get(collection + "?size=100")).andExpect(jsonPath("$.page.totalElements").value(7))
                .andExpect(jsonPath("$.page.totalPages").value(1)).andExpect(jsonPath("$._links.next").doesNotExist())
                .andExpect(jsonPath("$._links.prev").doesNotExist()).andExpect(jsonPath("$._embedded.shipments[0].id").value(latest))
                .andExpect(jsonPath("$._embedded.shipments[0]._templates").doesNotExist());
        var mixed = body(mvc.perform(get(collection).accept(HAL_FORMS_JSON)));
        assertReadOnly(mixed);
        for (var item : mixed.at("/_embedded/shipments")) {
            if (item.get("status").asString().equals("CANCELLED")) {
                assertReadOnly(item);
            } else {
                assertThat(item.at("/_templates/default/method").asString()).isEqualTo("PATCH");
            }
        }
        assertThat(body(mvc.perform(get(collection))).toString()).doesNotContain("_templates");
        String next = href(0);
        for (int page = 0; page < 3; page++) {
            var result = mvc.perform(get(next).accept(HAL_FORMS_JSON)).andExpect(status().isOk())
                    .andExpect(content().contentType(HAL_FORMS_JSON)).andExpect(jsonPath("$.page.number").value(page))
                    .andExpect(jsonPath("$.page.size").value(2)).andExpect(jsonPath("$.page.totalElements").value(6))
                    .andExpect(jsonPath("$.page.totalPages").value(3)).andExpect(jsonPath("$._links.first.href").value(href(0)))
                    .andExpect(jsonPath("$._links.self.href").value(href(page))).andExpect(jsonPath("$._links.last.href").value(href(2)));
            JsonNode resource = body(result);
            assertReadOnly(resource);
            var items = resource.at("/_embedded/shipments");
            assertThat(items.size()).isEqualTo(2);
            for (int i = 0; i < 2; i++) {
                String id = ids.get(2 * page + i);
                assertThat(items.get(i).get("id").asString()).isEqualTo(id);
                assertThat(items.get(i).at("/_templates/default/target").asString())
                        .isEqualTo(COLLECTION + "/" + id + "/status");
            }
            var links = resource.get("_links");
            assertThat(links.has("prev")).isEqualTo(page > 0);
            assertThat(links.has("next")).isEqualTo(page < 2);
            if (page > 0) {
                String previous = links.at("/prev/href").asString();
                assertThat(previous).isEqualTo(href(page - 1));
                mvc.perform(get(previous)).andExpect(jsonPath("$.page.number").value(page - 1));
            }
            if (page < 2) {
                next = links.at("/next/href").asString();
                assertThat(next).isEqualTo(href(page + 1));
            }
        }
        var outside = body(mvc.perform(get("/local" + href(10)).contextPath("/local").accept(HAL_FORMS_JSON)));
        assertReadOnly(outside);
        assertThat(outside.at("/_templates/default/target").asString()).isEqualTo("/local" + href(10));
        mvc.perform(get(href(10))).andExpect(status().isOk()).andExpect(jsonPath("$._embedded.shipments").isEmpty())
                .andExpect(jsonPath("$.page.number").value(10)).andExpect(jsonPath("$.page.totalElements").value(6))
                .andExpect(jsonPath("$._links.last.href").value(href(2))).andExpect(jsonPath("$._links.prev").doesNotExist())
                .andExpect(jsonPath("$._links.next").doesNotExist());
        mvc.perform(get(COLLECTION + "?status=CANCELLED")).andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$._embedded.shipments[0].status").value("CANCELLED"));
        verifyNoInteractions(provider);
    }

    private String href(int page) {
        return COLLECTION + "?status=CREATED&page=" + page + "&size=2";
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=-1", "size=101", "page=2147483647&size=100", "size=1.5",
            "page=999999999999", "status=unknown", "status=", "size=", "page=1&page=2", "sort=id", "page="})
    void refusesInvalidParameters(String query) throws Exception {
        mvc.perform(get(COLLECTION + "?" + query)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }
}
