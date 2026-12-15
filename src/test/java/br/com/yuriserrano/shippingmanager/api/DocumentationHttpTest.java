package br.com.yuriserrano.shippingmanager.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON_VALUE;
import static org.springframework.hateoas.MediaTypes.HAL_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DocumentationHttpTest extends ApiFixtures {

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @LocalServerPort
    int port;

    @AfterEach
    void closeClient() {
        client.close();
    }

    @Test
    void servesTheUiAndItsLocalDependencies() throws Exception {
        var redirect = exchange("GET", "/swagger-ui.html", "text/html", null, 302);
        String location = redirect.headers().firstValue("Location").orElseThrow();
        assertThat(URI.create(location).getPath()).isEqualTo("/swagger-ui/index.html");
        var index = exchange("GET", "/swagger-ui/index.html", "text/html", null, 200);
        assertThat(index.body()).contains("swagger-ui.css", "swagger-ui-bundle.js", "swagger-initializer.js");
        for (String file : List.of("index.css", "swagger-ui.css", "swagger-ui-bundle.js",
                "swagger-ui-standalone-preset.js", "swagger-initializer.js")) {
            String type = file.endsWith(".css") ? "text/css" : "text/javascript";
            var asset = exchange("GET", "/swagger-ui/" + file, type, null, 200);
            assertThat(asset.headers().firstValue("Content-Type").orElseThrow()).startsWith(type);
            assertThat(asset.body()).isNotBlank();
            if (file.equals("swagger-initializer.js")) {
                assertThat(asset.body()).contains("/v3/api-docs/swagger-config").doesNotContain("petstore.swagger.io");
            }
        }
        var config = get("/v3/api-docs/swagger-config", APPLICATION_JSON_VALUE);
        assertThat(config.get("validatorUrl").asString()).isEmpty();
        assertThat(config.get("url").asString()).isEqualTo("/v3/api-docs");
        var spec = get(config.get("url").asString(), "application/json,*/*");
        assertThat(spec.get("paths").values().stream().mapToInt(JsonNode::size).sum()).isEqualTo(9);
        verifyNoInteractions(provider);
    }

    @Test
    void keepsNegotiationAndRequestLimitsAtTheNetworkBoundary() throws Exception {
        String root = "/api/v1";
        var hal = exchange("GET", root, "*/*", null, 200);
        assertThat(hal.headers().firstValue("Content-Type").orElseThrow()).startsWith(HAL_JSON_VALUE);
        assertThat(hal.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(hal.body()).doesNotContain("_templates");
        exchange("GET", root, APPLICATION_JSON_VALUE, null, 406);
        exchange("GET", root, HAL_JSON_VALUE + ";q=0", null, 406);
        var forms = exchange("GET", root, HAL_JSON_VALUE + ";q=0, */*;q=0.4", null, 200);
        assertThat(forms.headers().firstValue("Content-Type").orElseThrow()).startsWith(HAL_FORMS_JSON_VALUE);
        assertThat(forms.body()).contains(ApiFixtures.REL + "register-quote");
        String accept = HAL_FORMS_JSON_VALUE + ", " + APPLICATION_PROBLEM_JSON_VALUE;
        var scale = exchange("POST", root + "/quotes", accept, QUOTE.replace("2.41", "1e-999999999"), 400);
        assertThat(json.readTree(scale.body()).get("code").asString()).isEqualTo("INVALID_BODY");
        var excessive = exchange("POST", root + "/quotes", accept, QUOTE + " ".repeat(65536), 413);
        assertThat(json.readTree(excessive.body()).get("code").asString()).isEqualTo("CONTENT_TOO_LARGE");
        verifyNoInteractions(provider);
    }

    @Test
    void executesPublishedRequestsAndComparesDynamicControlsWithTheirExamples() throws Exception {
        var paths = get("/v3/api-docs", APPLICATION_JSON_VALUE).get("paths");
        var register = paths.get("/api/v1/quotes").get("post");
        var create = paths.get("/api/v1/shipments").get("post");
        var transition = paths.get("/api/v1/shipments/{id}/status").get("patch");
        var incomplete = exchange("POST", "/api/v1/quotes", "*/*", example(register).replace("\"01001000\"", "null"), 400);
        assertThat(json.readTree(incomplete.body())).isEqualTo(problem(register, "400"));
        var quote = submit(register, "POST", "/api/v1/quotes", example(register), 201);
        var advertised = sample(register, "201", "available");
        String quoteId = quote.get("id").asString();
        assertThat(quote.get("options")).isEqualTo(advertised.get("options"));
        assertThat(quote.get("chargeableWeightKg")).isEqualTo(advertised.get("chargeableWeightKg"));
        assertThat(quote.get("_templates")).isEqualTo(json.readTree(advertised.get("_templates").toString()
                .replace(advertised.get("id").asString(), quoteId)));

        String command = example(create).replace(advertised.get("id").asString(), quoteId);
        var invalid = exchange("POST", "/api/v1/shipments", "*/*", command.replace("STANDARD", "UNKNOWN"), 400);
        assertThat(json.readTree(invalid.body())).isEqualTo(problem(create, "400"));
        var shipment = submit(create, "POST", "/api/v1/shipments", command, 201);
        var created = sample(create, "201", "created");
        String id = shipment.get("id").asString();
        assertThat(shipment.get("_templates")).isEqualTo(json.readTree(created.get("_templates").toString()
                .replace(created.get("id").asString(), id)));
        var updated = submit(transition, "PATCH", "/api/v1/shipments/" + id + "/status", example(transition), 200);
        var dispatched = sample(transition, "200", "dispatched");
        assertThat(updated.get("status")).isEqualTo(dispatched.get("status"));
        assertThat(updated.get("_templates")).isEqualTo(json.readTree(dispatched.get("_templates").toString()
                .replace(dispatched.get("id").asString(), id)));
        var consumed = get(quote.at("/_links/self/href").asString(), HAL_FORMS_JSON_VALUE);
        assertThat(consumed.at("/_templates/default/method").asString()).isEqualTo("GET");
        assertThat(consumed.at("/_templates/default/target")).isEqualTo(quote.at("/_links/self/href"));
        assertThat(consumed.get("_links").has(ApiFixtures.REL + "create-shipment")).isFalse();

        var conflict = exchange("POST", "/api/v1/shipments", "*/*", command, 409);
        assertThat(json.readTree(conflict.body())).isEqualTo(problem(create, "409"));
        var other = submit(register, "POST", "/api/v1/quotes", example(register), 201);
        when(clock.instant()).thenReturn(NOW.minusNanos(1));
        String invalidTime = example(create).replace(advertised.get("id").asString(), other.get("id").asString());
        var internal = exchange("POST", "/api/v1/shipments", "*/*", invalidTime, 500);
        assertThat(json.readTree(internal.body())).isEqualTo(problem(create, "500"));
    }

    private String example(JsonNode op) {
        return op.at("/requestBody/content").get(APPLICATION_JSON_VALUE).get("example").toString();
    }

    private JsonNode sample(JsonNode op, String code, String name) {
        return op.get("responses").get(code).get("content").get(HAL_FORMS_JSON_VALUE).get("examples").get(name).get("value");
    }

    private JsonNode problem(JsonNode op, String code) {
        return op.get("responses").get(code).get("content").get(APPLICATION_PROBLEM_JSON_VALUE).get("example");
    }

    private JsonNode submit(JsonNode op, String method, String path, String body, int status) throws Exception {
        var response = exchange(method, path, HAL_FORMS_JSON_VALUE, body, status);
        var resource = json.readTree(response.body());
        if (status == 201) {
            assertThat(response.headers().firstValue("Location")).contains(resource.at("/_links/self/href").asString());
        }
        assertThat(op.get("responses").has(Integer.toString(status))).isTrue();
        return resource;
    }

    private JsonNode get(String path, String accept) throws Exception {
        return json.readTree(exchange("GET", path, accept, null, 200).body());
    }

    private HttpResponse<String> exchange(String method, String path, String accept, String body, int status) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(30)).header("Accept", accept);
        if (body != null) {
            request.header("Content-Type", APPLICATION_JSON_VALUE).method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("%s %s", method, path).isEqualTo(status);
        return response;
    }
}
