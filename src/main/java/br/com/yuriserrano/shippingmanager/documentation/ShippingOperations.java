package br.com.yuriserrano.shippingmanager.documentation;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import br.com.yuriserrano.shippingmanager.api.ShippingRelations;

import static br.com.yuriserrano.shippingmanager.documentation.ShippingSchemas.ref;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON_VALUE;
import static org.springframework.hateoas.MediaTypes.HAL_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

@Component
final class ShippingOperations implements OpenApiCustomizer {

    private final ObjectNode examples;

    ShippingOperations(JsonMapper mapper) throws IOException {
        var resource = new ClassPathResource("openapi/examples.json");
        examples = mapper.readValue(resource.getContentAsByteArray(), ObjectNode.class);
    }

    @Override
    public void customise(OpenAPI api) {
        new ShippingSchemas(api.getComponents()).customize();
        api.getComponents().addSchemas("FieldIssue", new ObjectSchema().additionalProperties(false)
                .addProperty("field", new StringSchema().description("Public request body field name."))
                .addProperty("reason", new StringSchema()._enum(List.of("required", "invalid")))
                .required(List.of("field", "reason")));
        api.getComponents().addSchemas("Problem", new ObjectSchema()
                .addProperty("type", new StringSchema().format("uri"))
                .addProperty("title", new StringSchema()).addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema()).addProperty("instance", new StringSchema().format("uri-reference"))
                .addProperty("code", new StringSchema().description("Stable public identifier for the reported problem."))
                .addProperty("errors", new ArraySchema().items(ref("FieldIssue")).minItems(1).maxItems(6)
                        .description("Optional on 400. Sorted by field. required means missing or null, invalid means "
                                + "a failed field conversion. Omitted for unreadable JSON and cross-field constraints."))
                .required(List.of("type", "title", "status", "detail", "instance", "code")));
        api.getPaths().values().forEach(path -> path.readOperations().forEach(this::describe));
    }

    private void describe(Operation operation) {
        if (operation.getParameters() != null) {
            operation.getParameters().stream().filter(p -> "path".equals(p.getIn())).forEach(p ->
                    p.schema(new StringSchema().format("uuid")).description("UUID from the resource self link."));
        }
        var responses = new ApiResponses();
        operation.setResponses(responses);
        switch (operation.getOperationId()) {
            case "discoverApi" -> success(responses, 200, "ApiRoot", "discovery");
            case "listShippingMethods" -> success(responses, 200, "Catalog", "catalog");
            case "registerQuote" -> {
                request(operation, Map.of("origin", "01001000", "destination", "13010000",
                        "actualWeightKg", new BigDecimal("2.41"), "lengthCm", 10, "widthCm", 10, "heightCm", 10));
                success(responses, 201, "Quote", "available", "withoutExpress");
                error(responses, 422, "POSTAL_CODE_NOT_FOUND. A well-formed CEP does not exist.");
                error(responses, 502, "Invalid provider reply. POSTAL_CODE_UNEXPECTED_RESPONSE, POSTAL_CODE_EMPTY_RESPONSE, "
                        + "POSTAL_CODE_MALFORMED_RESPONSE or POSTAL_CODE_INVALID_LOCATION.");
                error(responses, 503, "POSTAL_CODE_UNAVAILABLE, POSTAL_CODE_CONNECTION_FAILED, "
                        + "POSTAL_CODE_CONNECTION_TIMEOUT or POSTAL_CODE_RESPONSE_TIMEOUT.", "timeout");
            }
            case "getQuote" -> {
                success(responses, 200, "Quote", "available", "withoutExpress", "expired", "consumed");
                error(responses, 404, "QUOTE_NOT_FOUND.");
            }
            case "createShipment" -> {
                request(operation, Map.of("quoteId", examples.at("/available/id").asString(), "method", "STANDARD"));
                success(responses, 201, "Shipment", "created");
                error(responses, 404, "QUOTE_NOT_FOUND.");
                error(responses, 409, "QUOTE_EXPIRED or QUOTE_ALREADY_USED.", "conflict");
                error(responses, 422, "METHOD_UNAVAILABLE. Choose an option from this quote.");
            }
            case "getShipment" -> {
                success(responses, 200, "Shipment", "created", "dispatched", "delivered", "cancelled");
                error(responses, 404, "SHIPMENT_NOT_FOUND.", "missing");
            }
            case "listShipments" -> {
                operation.setParameters(List.of(
                        new QueryParameter().name("status").description("Exact status name. Omit for all states.")
                                .schema(ref("ShipmentStatus")),
                        new QueryParameter().name("page").description("Zero-based page index.")
                                .schema(new IntegerSchema().minimum(BigDecimal.ZERO).maximum(BigDecimal.valueOf(Integer.MAX_VALUE))._default(0)),
                        new QueryParameter().name("size").description("Maximum results per page.")
                                .schema(new IntegerSchema().minimum(BigDecimal.ONE).maximum(BigDecimal.valueOf(100))._default(20))));
                success(responses, 200, "ShipmentPage", "firstPage", "filtered");
            }
            case "transitionShipment" -> {
                request(operation, Map.of("status", "DISPATCHED"));
                success(responses, 200, "Shipment", "dispatched", "delivered", "cancelled");
                error(responses, 404, "SHIPMENT_NOT_FOUND.");
                error(responses, 409, "INVALID_TRANSITION. Read the current shipment before retrying.");
            }
            case "getTracking" -> {
                success(responses, 200, "History", "tracking");
                error(responses, 404, "SHIPMENT_NOT_FOUND.");
            }
            default -> throw new IllegalStateException("Undocumented operation " + operation.getOperationId());
        }
        if (operation.getOperationId().equals("createShipment") || operation.getOperationId().equals("transitionShipment")) {
            error(responses, 503, "LOCK_TIMEOUT. Temporary contention. No automatic retry or guaranteed delay. "
                    + "Recheck the quote or shipment first. A quote may expire or be consumed and a transition may "
                    + "become unavailable.", operation.getOperationId().equals("createShipment") ? "lockTimeout" : "transitionTimeout");
        }
        boolean hasParameters = operation.getParameters() != null && !operation.getParameters().isEmpty();
        if (operation.getRequestBody() != null || hasParameters) {
            String invalid = operation.getRequestBody() == null ? "INVALID_INPUT."
                    : "INVALID_INPUT for values, INVALID_BODY for unreadable or structurally invalid JSON, "
                    + "BAD_REQUEST for missing or null required fields. See optional errors.";
            error(responses, 400, invalid, switch (operation.getOperationId()) {
                case "registerQuote" -> "validation";
                case "createShipment" -> "invalidMethod";
                default -> null;
            });
        }
        if (operation.getRequestBody() != null) {
            error(responses, 413, "CONTENT_TOO_LARGE. The request exceeds 64 KiB.");
            var unsupported = error(responses, 415, "UNSUPPORTED_MEDIA_TYPE. Send application/json.");
            if (operation.getOperationId().equals("transitionShipment")) {
                unsupported.addHeaderObject("Accept-Patch", header("Supported patch document type.", APPLICATION_JSON_VALUE));
            }
        }
        error(responses, 405, "METHOD_NOT_ALLOWED when using an unsupported verb on this path.")
                .addHeaderObject("Allow", header("Methods permitted on the requested path.", null));
        error(responses, 406, "NOT_ACCEPTABLE. Request HAL or HAL-FORMS.");
        error(responses, 500, "INTERNAL_ERROR. Internal diagnostics are withheld.",
                operation.getOperationId().equals("createShipment") ? "internal" : null);
    }

    private static void request(Operation operation, Map<String, Object> example) {
        operation.getRequestBody().getContent().get(APPLICATION_JSON_VALUE).setExample(example);
    }

    private void success(ApiResponses responses, int status, String schema, String... names) {
        var hal = new MediaType().schema(ref(schema));
        var forms = new MediaType().schema(ref(schema + "Forms"));
        for (String name : names) {
            ObjectNode example = (ObjectNode) examples.required(name);
            forms.addExamples(name, new Example().value(example));
            var plain = example.deepCopy();
            plain.remove("_templates");
            plain.path("_embedded").path(ShippingRelations.SHIPMENTS)
                    .forEach(item -> ((ObjectNode) item).remove("_templates"));
            hal.addExamples(name, new Example().value(plain));
        }
        var response = response(status == 201 ? "Created." : "Successful retrieval or update.")
                .content(new Content().addMediaType(HAL_JSON_VALUE, hal).addMediaType(HAL_FORMS_JSON_VALUE, forms));
        if (status == 201) {
            response.addHeaderObject("Location", new Header().description("Created resource URI, identical to _links.self.href.")
                    .schema(new StringSchema().format("uri-reference")));
        }
        responses.addApiResponse(Integer.toString(status), response);
    }

    private ApiResponse error(ApiResponses responses, int status, String detail) {
        return error(responses, status, detail, null);
    }

    private ApiResponse error(ApiResponses responses, int status, String detail, String sample) {
        var problem = new MediaType().schema(ref("Problem"));
        if (sample != null) {
            problem.setExample(examples.required(sample));
        }
        var response = response(detail + " No body if application/problem+json is excluded.")
                .content(new Content().addMediaType(APPLICATION_PROBLEM_JSON_VALUE, problem));
        responses.addApiResponse(Integer.toString(status), response);
        return response;
    }

    private static ApiResponse response(String description) {
        return new ApiResponse().description(description)
                .addHeaderObject("Cache-Control", header("Do not store this response.", "no-store"))
                .addHeaderObject("Vary", header("Representation varies with Accept.", "Accept"));
    }

    private static Header header(String description, String value) {
        return new Header().description(description).schema(new StringSchema()).example(value);
    }
}
