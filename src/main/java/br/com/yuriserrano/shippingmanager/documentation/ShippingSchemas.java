package br.com.yuriserrano.shippingmanager.documentation;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.NumberSchema;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;

import br.com.yuriserrano.shippingmanager.api.ShippingRelations;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

/** Retain inferred DTO fields and replace framework wrappers with their serialized HAL shapes. */
final class ShippingSchemas {

    private final Components components;

    ShippingSchemas(Components components) {
        this.components = components;
    }

    void customize() {
        components.getSchemas().remove("MultiValueMapStringString");
        components.getSchemas().remove("EmbeddedWrapper");
        components.getSchemas().remove("PagedModelEmbeddedWrapper");
        components.addSchemas("ShippingMethod", names(ShippingMethod.values()));
        components.addSchemas("ShipmentStatus", names(ShipmentStatus.values())
                .description("Recognized names. Only the choices in the current change-status form are available."));
        commands();
        forms();
        resources();
    }

    private Schema<?> schema(String name) {
        return components.getSchemas().get(name);
    }

    private void commands() {
        var quote = schema("QuoteRequest");
        quote.additionalProperties(false).description("""
                One package. Dimensions must total at most 200 cm. Volumetric kg = length × width × height / 6000.
                Round the greater of actual and volumetric kg upward to 0.1 kg, preserving exact multiples.
                Chargeable weight cannot exceed 30 kg. EXPRESS requires at most 10 chargeable kg and no side over 60 cm.
                """);
        for (String key : List.of("origin", "destination")) {
            quote.addProperty(key, new StringSchema().pattern("^[0-9]{8}$")
                    .description("Brazilian CEP. Send eight digits as a string to preserve leading zeros."));
        }
        quote.addProperty("actualWeightKg", new NumberSchema().exclusiveMinimumValue(BigDecimal.ZERO)
                .maximum(BigDecimal.valueOf(30)).description("Exact decimal kilograms, greater than zero."));
        for (String name : List.of("lengthCm", "widthCm", "heightCm")) {
            quote.addProperty(name, new NumberSchema().minimum(BigDecimal.ONE)
                    .maximum(BigDecimal.valueOf(100)).description("Exact decimal centimeters."));
        }
        schema("Create").additionalProperties(false)
                .addProperty("quoteId", new StringSchema().format("uuid").description("Replace with your available quote ID."))
                .addProperty("method", ref("ShippingMethod"));
        schema("Transition").additionalProperties(false).addProperty("status", ref("ShipmentStatus"));
    }

    private void resources() {
        resource("RepresentationModelObject", "ApiRoot", null, "self", ShippingRelations.SHIPPING_METHODS,
                ShippingRelations.SHIPMENTS, ShippingRelations.REGISTER_QUOTE);
        resource("EntityModelCatalog", "Catalog", null, "self", "up")
                .addProperty("methods", array("ShippingMethod"));
        resource("EntityModelQuote", "Quote", ShippingRelations.CREATE_SHIPMENT, "self", ShippingRelations.ROOT)
                .addProperty("zone", names(ShippingZone.values()))
                .description("Original package and options. Available only from creation until expiry (exclusive) and before use.");
        resource("EntityModelView", "Shipment", ShippingRelations.CHANGE_STATUS, "self", ShippingRelations.QUOTE,
                ShippingRelations.TRACKING, "collection")
                .addProperty("method", ref("ShippingMethod")).addProperty("status", ref("ShipmentStatus"));
        resource("EntityModelHistory", "History", null, "self", ShippingRelations.SHIPMENT);
        schema("Option").addProperty("method", ref("ShippingMethod"));
        schema("Event").addProperty("status", ref("ShipmentStatus"));
        for (String name : List.of("Option", "Shipment")) {
            schema(name).addProperty("currency", new StringSchema()._enum(List.of("BRL")))
                    .addProperty("price", new NumberSchema().description("Historical price in reais, exact to the centavo."));
        }
        for (String name : List.of("Option", "Event", "PageMetadata")) {
            requireFields(schema(name));
        }

        withForm("ApiRoot", "PostForm");
        withForm("Catalog", "ReadForm");
        withForm("History", "ReadForm");
        withForm("Quote", null)
                .addOneOfItem(variant("available", new BooleanSchema()._enum(List.of(true)), "PostForm"))
                .addOneOfItem(variant("available", new BooleanSchema()._enum(List.of(false)), "ReadForm"));
        withForm("Shipment", null)
                .addOneOfItem(variant("status", new StringSchema()._enum(List.of("CREATED", "DISPATCHED",
                        "IN_TRANSIT", "OUT_FOR_DELIVERY")), "PatchForm"))
                .addOneOfItem(variant("status", new StringSchema()._enum(List.of("DELIVERED", "CANCELLED")), "ReadForm"));
        components.addSchemas("ShipmentPage", page("Shipment").additionalProperties(false));
        components.addSchemas("ShipmentPageForms", page("ShipmentForms").addProperty("_templates", ref("ReadForm"))
                .addRequiredItem("_templates").additionalProperties(false));
    }

    private Schema<?> resource(String inferred, String name, String conditional, String... links) {
        Schema<?> model = components.getSchemas().remove(inferred);
        model.getProperties().remove("links");
        var relations = links(links);
        if (conditional != null) {
            relations.addProperty(conditional, ref("Link"));
        }
        model.addProperty("_links", relations);
        requireFields(model);
        components.addSchemas(name, model);
        return model;
    }

    private static void requireFields(Schema<?> model) {
        model.setRequired(List.copyOf(model.getProperties().keySet()));
    }

    // Call required on the typed ObjectSchema before Swagger's fluent methods return a raw Schema.
    private static Schema<?> page(String item) {
        return new ObjectSchema().required(List.of("page", "_embedded", "_links"))
                .addProperty("page", ref("PageMetadata"))
                .addProperty("_embedded", new ObjectSchema().addProperty(ShippingRelations.SHIPMENTS, array(item))
                        .addRequiredItem(ShippingRelations.SHIPMENTS))
                .addProperty("_links", links("self", "first", "last")
                        .addProperty("prev", ref("Link")).addProperty("next", ref("Link")));
    }

    private static Schema<?> links(String... names) {
        var links = new ObjectSchema();
        for (String name : names) {
            links.addProperty(name, ref("Link")).addRequiredItem(name);
        }
        return links;
    }

    private void forms() {
        components.addSchemas("Link", new ObjectSchema().addProperty("href", new StringSchema().format("uri-reference"))
                .addRequiredItem("href").description("Origin-relative URI. Follow links rather than constructing identifiers."));
        components.addSchemas("Choices", new ObjectSchema().required(List.of("inline", "minItems", "maxItems"))
                .addProperty("inline", new ArraySchema().items(new StringSchema()))
                .addProperty("minItems", new IntegerSchema()).addProperty("maxItems", new IntegerSchema())
                .description("Choose exactly one listed value."));
        components.addSchemas("FormField", new ObjectSchema().required(List.of("name", "type", "required"))
                .addProperty("name", new StringSchema()).addProperty("type", new StringSchema()._enum(List.of("text", "number")))
                .addProperty("required", new BooleanSchema()).addProperty("readOnly", new BooleanSchema())
                .addProperty("value", new StringSchema().description("Include the fixed quote ID unchanged."))
                .addProperty("options", ref("Choices")));
        components.addSchemas("ReadForm", templates(new ObjectSchema().required(List.of("method", "target", "properties"))
                .additionalProperties(false)
                .addProperty("method", new StringSchema()._enum(List.of("GET")))
                .addProperty("target", new StringSchema().format("uri-reference").description("Same URI as self."))
                .addProperty("properties", array("FormField").maxItems(0))));
        components.addSchemas("PostForm", mutation("POST"));
        components.addSchemas("PatchForm", mutation("PATCH"));
    }

    private static Schema<?> mutation(String method) {
        return templates(new ObjectSchema().required(List.of("method", "target", "contentType", "properties"))
                .additionalProperties(false)
                .addProperty("method", new StringSchema()._enum(List.of(method)))
                .addProperty("target", new StringSchema().format("uri-reference"))
                .addProperty("contentType", new StringSchema()._enum(List.of("application/json")))
                .addProperty("properties", array("FormField").minItems(1)));
    }

    private static Schema<?> templates(Schema<?> template) {
        return new ObjectSchema().addProperty("default", template).addRequiredItem("default")
                .additionalProperties(false);
    }

    private static Schema<?> variant(String field, Schema<?> condition, String form) {
        return new ObjectSchema().addProperty(field, condition).addProperty("_templates", ref(form));
    }

    private Schema<?> withForm(String name, String form) {
        Schema<?> plain = schema(name);
        plain.setAdditionalProperties(false);
        var model = new ObjectSchema();
        model.setProperties(new LinkedHashMap<>(plain.getProperties()));
        model.setDescription(plain.getDescription());
        model.addProperty("_templates", form == null ? new ObjectSchema() : ref(form));
        model.setAdditionalProperties(false);
        requireFields(model);
        components.addSchemas(name + "Forms", model);
        return model;
    }

    private static StringSchema names(Enum<?>[] values) {
        var schema = new StringSchema();
        schema.setEnum(Arrays.stream(values).map(Enum::name).toList());
        return schema;
    }

    private static Schema<?> array(String item) {
        return new ArraySchema().items(ref(item));
    }

    static Schema<?> ref(String name) {
        return new Schema<>().$ref("#/components/schemas/" + name);
    }
}
