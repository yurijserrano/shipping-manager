package br.com.yuriserrano.shippingmanager.api;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON_VALUE;
import static org.springframework.hateoas.MediaTypes.HAL_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OpenApiContractTest extends ApiFixtures {

    private JsonNode spec;
    private JsonNode schemas;

    @BeforeEach
    void loadSpecification() throws Exception {
        spec = body(mvc.perform(get("/v3/api-docs").accept(APPLICATION_JSON))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON)));
        schemas = spec.at("/components/schemas");
    }

    @Test
    void publishesOnlyBusinessOperationsAndResolvablePublicModels() {
        assertThat(spec.path("openapi").asString()).isEqualTo("3.1.0");
        assertThat(spec.at("/info/title").asString()).isEqualTo("Shipping Manager");
        assertThat(spec.at("/info/version").asString()).isEqualTo("1.0.0");
        assertThat(spec.at("/info/description").asString()).contains("API v1 uses /api/v1. Application build 1.0.0.");
        assertThat(spec.at("/servers/0/url").asString()).isEqualTo("/");
        assertThat(spec.at("/info/description").asString()).contains("64 KiB", "depth 4", "128", "1024", "512", "2048",
                "q=0", "application/prs.hal-forms+json, application/problem+json");
        assertThat(spec.at("/info/description").asString()).contains("RFC 9457 Problem Details when accepted",
                "Servlet container or infrastructure errors", "before MVC or outside its handler",
                "different representation or no body", "HTTP status and protocol headers");
        assertThat(spec.toString()).doesNotContain("event_order", "eventOrder", "ActionModel", "EntityModel",
                "EmbeddedWrapper", "MultiValueMap", "CLOCK_REGRESSION", "INCONSISTENT_HISTORY", "securitySchemes");
        verifyReferences(spec);
        var operations = new ArrayList<String>();
        spec.get("paths").properties().forEach(path -> path.getValue().properties().forEach(entry -> {
            var op = entry.getValue();
            operations.add(entry.getKey() + " " + path.getKey() + " " + op.get("operationId").asString());
            assertThat(op.path("summary").asString()).isNotBlank();
            assertThat(op.path("description").asString()).isNotBlank();
            assertThat(op.get("tags").size()).isOne();
            if (path.getKey().contains("{id}")) {
                var id = op.at("/parameters/0");
                assertThat(id.get("in").asString()).isEqualTo("path");
                assertThat(id.get("name").asString()).isEqualTo("id");
                assertThat(id.get("required").asBoolean()).isTrue();
                assertThat(id.at("/schema/format").asString()).isEqualTo("uuid");
            }
            verifyResponses(op, entry.getKey());
        }));
        assertThat(operations).containsExactlyInAnyOrder(
                "get /api/v1 discoverApi", "get /api/v1/shipping-methods listShippingMethods",
                "post /api/v1/quotes registerQuote", "get /api/v1/quotes/{id} getQuote",
                "post /api/v1/shipments createShipment", "get /api/v1/shipments listShipments",
                "get /api/v1/shipments/{id} getShipment", "patch /api/v1/shipments/{id}/status transitionShipment",
                "get /api/v1/shipments/{id}/tracking getTracking");
    }

    @Test
    void identifiesExtensionRelationsWithoutAliasesOrCollisions() {
        var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (String model : List.of("ApiRoot", "Catalog", "Quote", "Shipment", "History", "ShipmentPage")) {
            names.addAll(schemas.get(model).at("/properties/_links/properties").propertyNames());
        }
        assertThat(names).containsExactlyInAnyOrder("self", "up", "first", "last", "prev", "next", "collection",
                REL + "root", REL + "shipping-methods", REL + "shipments", REL + "register-quote",
                REL + "create-shipment", REL + "change-status", REL + "quote", REL + "tracking", REL + "shipment");
        String description = spec.at("/info/description").asString();
        assertThat(description).contains(REL);
        for (String key : names) {
            if (key.startsWith(REL)) {
                String name = key.substring(REL.length());
                String method = switch (name) {
                    case "register-quote", "create-shipment" -> "POST";
                    case "change-status" -> "PATCH";
                    default -> "GET";
                };
                assertThat(description).as("Document %s with its method", name)
                        .containsPattern("\\b" + method + "\\W+" + name + "(?![\\w-])");
            }
        }
    }

    private void verifyReferences(JsonNode node) {
        if (node.has("$ref")) {
            String reference = node.get("$ref").asString();
            assertThat(reference).startsWith("#/components/schemas/");
            assertThat(spec.at(reference.substring(1)).isObject()).as(reference).isTrue();
        }
        assertThat(node.has("security")).isFalse();
        node.values().forEach(this::verifyReferences);
    }

    private void verifyResponses(JsonNode op, String verb) {
        var responses = op.get("responses");
        var unavailable = responses.path("503");
        switch (op.get("operationId").asString()) {
            case "createShipment", "transitionShipment" -> {
                assertThat(unavailable.get("description").asString()).contains("LOCK_TIMEOUT", "Recheck");
                assertThat(unavailable.get("content").get(APPLICATION_PROBLEM_JSON_VALUE)
                        .at("/example/code").asString()).isEqualTo("LOCK_TIMEOUT");
            }
            case "registerQuote" -> assertThat(unavailable.get("description").asString())
                    .contains("POSTAL_CODE_").doesNotContain("LOCK_TIMEOUT");
            default -> assertThat(unavailable.isMissingNode()).isTrue();
        }
        String success = verb.equals("post") ? "201" : "200";
        var ok = responses.get(success);
        assertThat(ok.get("content").propertyNames()).containsExactlyInAnyOrder(HAL_JSON_VALUE, HAL_FORMS_JSON_VALUE);
        assertThat(ok.get("headers").has("Location")).isEqualTo(verb.equals("post"));
        assertThat(responses.at("/405/headers/Allow").isObject()).isTrue();
        assertThat(responses.propertyNames()).contains("405", "406", "500");
        if (!verb.equals("get")) {
            assertThat(responses.propertyNames()).contains("400", "413", "415");
        }
        responses.properties().forEach(entry -> {
            var response = entry.getValue();
            assertThat(response.at("/headers/Cache-Control/example").asString()).isEqualTo("no-store");
            assertThat(response.at("/headers/Vary/example").asString()).isEqualTo("Accept");
            if (entry.getKey().equals(success)) {
                response.get("content").values().forEach(media -> assertThat(media.get("examples").size()).isPositive());
            } else {
                var error = response.get("content").get(APPLICATION_PROBLEM_JSON_VALUE);
                assertThat(error.at("/schema/$ref").asString()).endsWith("/Problem");
                if (error.has("example")) {
                    assertThat(error.at("/example/status").asInt()).isEqualTo(Integer.parseInt(entry.getKey()));
                }
            }
        });
    }

    @Test
    void describesStrictCommandsDecimalsAndFailureCategories() {
        command("/quotes", "post", "QuoteRequest", "origin", "destination", "actualWeightKg", "lengthCm", "widthCm", "heightCm");
        command("/shipments", "post", "Create", "quoteId", "method");
        command("/shipments/{id}/status", "patch", "Transition", "status");
        var props = schemas.at("/QuoteRequest/properties");
        assertThat(props.at("/origin/pattern").asString()).isEqualTo("^[0-9]{8}$");
        assertThat(props.at("/actualWeightKg/exclusiveMinimum").asInt()).isZero();
        assertThat(props.at("/actualWeightKg/maximum").asInt()).isEqualTo(30);
        for (String name : List.of("lengthCm", "widthCm", "heightCm")) {
            assertThat(props.get(name).get("minimum").asInt()).isOne();
            assertThat(props.get(name).get("maximum").asInt()).isEqualTo(100);
        }
        for (String field : List.of("actualWeightKg", "lengthCm", "widthCm", "heightCm")) {
            decimal(props.get(field));
            decimal(schemas.at("/Quote/properties/" + field));
        }
        decimal(schemas.at("/Option/properties/price"));
        decimal(schemas.at("/Shipment/properties/price"));
        assertThat(schemas.at("/Problem/properties").propertyNames())
                .containsExactlyInAnyOrder("title", "type", "status", "detail", "instance", "code", "errors");
        assertThat(schemas.at("/Problem/required").values().stream().map(JsonNode::asString)).doesNotContain("errors");
        assertThat(schemas.at("/Problem/properties/errors/items/$ref").asString()).endsWith("/FieldIssue");
        assertThat(schemas.at("/Problem/properties/errors/maxItems").asInt()).isEqualTo(6);
        assertThat(schemas.at("/FieldIssue/properties/reason/enum").values().stream().map(JsonNode::asString))
                .containsExactly("required", "invalid");
        assertThat(operation("/quotes", "post").get("responses").propertyNames()).contains("422", "502", "503");
        assertThat(operation("/shipments", "post").get("responses").propertyNames()).contains("404", "409", "422");
        assertThat(operation("/shipments/{id}/status", "patch").at("/responses/415/headers/Accept-Patch/example")
                .asString()).isEqualTo("application/json");
    }

    private void command(String path, String verb, String model, String... fields) {
        var request = operation(path, verb).get("requestBody");
        assertThat(request.get("required").asBoolean()).isTrue();
        assertThat(request.get("content").propertyNames()).containsExactly(APPLICATION_JSON_VALUE);
        var media = request.get("content").get(APPLICATION_JSON_VALUE);
        assertThat(media.at("/schema/$ref").asString()).endsWith("/" + model);
        assertThat(media.get("example").propertyNames()).containsExactlyInAnyOrder(fields);
        var schema = schemas.get(model);
        assertThat(schema.get("required").values().stream().map(JsonNode::asString).toList())
                .containsExactlyInAnyOrder(fields);
        assertThat(schema.get("additionalProperties").asBoolean()).isFalse();
    }

    private void decimal(JsonNode field) {
        assertThat(field.get("type").asString()).isEqualTo("number");
        assertThat(field.has("format")).isFalse();
        assertThat(field.has("multipleOf")).isFalse();
    }

    @Test
    void describesTheRealPageAndConditionalTemplates() {
        var params = operation("/shipments", "get").get("parameters");
        assertThat(params.values().stream().map(p -> p.get("name").asString()).toList())
                .containsExactly("status", "page", "size");
        assertThat(params.at("/1/schema/default").asInt()).isZero();
        assertThat(params.at("/2/schema/default").asInt()).isEqualTo(20);
        assertThat(params.at("/2/schema/minimum").asInt()).isOne();
        assertThat(params.at("/2/schema/maximum").asInt()).isEqualTo(100);
        assertThat(schemas.at("/ShipmentPageForms/properties/_embedded/properties")
                .get(REL + "shipments").at("/items/$ref").asString())
                .endsWith("/ShipmentForms");
        for (String name : List.of("Quote", "Shipment")) {
            var resource = schemas.get(name);
            assertThat(resource.get("properties").has("_links")).isTrue();
            assertThat(resource.get("properties").has("_templates")).isFalse();
            assertThat(schemas.get(name + "Forms").get("oneOf").size()).isEqualTo(2);
        }
        for (String name : List.of("ApiRoot", "Catalog", "Quote", "Shipment", "History", "ShipmentPage")) {
            assertThat(schemas.get(name).get("additionalProperties").asBoolean()).isFalse();
            var model = schemas.get(name + "Forms");
            assertThat(model.get("properties").has("_templates")).isTrue();
            assertThat(model.get("required").values().stream().map(JsonNode::asString)).contains("_templates");
        }
        for (String name : List.of("ReadForm", "PostForm", "PatchForm")) {
            assertThat(schemas.at("/" + name + "/required/0").asString()).isEqualTo("default");
        }
        var read = schemas.at("/ReadForm/properties/default/properties");
        assertThat(read.at("/method/enum/0").asString()).isEqualTo("GET");
        assertThat(read.has("contentType")).isFalse();
        assertThat(read.at("/properties/maxItems").asInt()).isZero();
        for (String action : List.of("PostForm", "PatchForm")) {
            assertThat(schemas.at("/" + action + "/properties/default/properties/method/enum/0").asString())
                    .isEqualTo(action.equals("PostForm") ? "POST" : "PATCH");
        }
    }

    private JsonNode operation(String suffix, String verb) {
        return spec.get("paths").get("/api/v1" + suffix).get(verb);
    }
}
