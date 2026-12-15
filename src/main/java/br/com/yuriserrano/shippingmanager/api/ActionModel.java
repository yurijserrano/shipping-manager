package br.com.yuriserrano.shippingmanager.api;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.hateoas.AffordanceModel;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.Link;
import org.springframework.hateoas.MediaTypes;
import org.springframework.hateoas.mediatype.Affordances;
import org.springframework.hateoas.mediatype.hal.forms.HalFormsOptions;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

/**
 * One resource-specific action. The standard options registry is keyed by class and property,
 * and Spring makes PATCH fields optional. Keep choices on this snapshot and retain the input's
 * required flags. Only the HAL-FORMS mapper includes the template.
 */
final class ActionModel<T> extends EntityModel<T> {

    private Map<String, Template> templates = Map.of();

    ActionModel(T content, Link... links) {
        super(content, List.of(links));
    }

    void action(Link target, HttpMethod method, Class<? extends ApiRequest> input, Function<String, Field> fields) {
        var action = Affordances.of(target).afford(method).withName(target.getRel().value())
                .withInput(input).withInputMediaType(MediaType.APPLICATION_JSON).toLink();
        AffordanceModel form = action.getAffordances().getFirst().getAffordanceModel(MediaTypes.HAL_FORMS_JSON);
        var properties = form.createProperties((payload, property) -> {
            Field field = fields.apply(property.getName());
            return new Property(property.getName(), "text", property.isRequired(), field.value() != null,
                    field.value(), field.options());
        });
        templates = Map.of(form.getName(), new Template(form.getHttpMethod().name(), form.getLink().getHref(),
                form.getInput().getPrimaryMediaType().toString(), properties));
        // Publish the link once. Attaching the unmodified affordance would generate a second, generic template.
        add(target);
    }

    public Map<String, Template> templates() {
        return templates;
    }

    interface Forms {
        @JsonProperty("_templates")
        @JsonInclude(JsonInclude.Include.NON_EMPTY)
        Map<String, Template> templates();
    }

    record Template(String method, String target, String contentType, List<Property> properties) {
    }

    @JsonInclude(JsonInclude.Include.NON_DEFAULT)
    record Property(String name, String type, boolean required, boolean readOnly, String value, HalFormsOptions options) {
    }

    record Field(String value, HalFormsOptions options) {
        static Field fixed(String value) {
            return new Field(value, null);
        }

        static Field choice(List<String> values) {
            return new Field(null, HalFormsOptions.inline(values).withMinItems(1L).withMaxItems(1L));
        }
    }
}
