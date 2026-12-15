package br.com.yuriserrano.shippingmanager.api;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.yuriserrano.shippingmanager.application.ShippingFacade;

import static br.com.yuriserrano.shippingmanager.api.ApiConfiguration.link;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@RestController
@RequestMapping(path = ApiConfiguration.ROOT, produces = {MediaTypes.HAL_JSON_VALUE, MediaTypes.HAL_FORMS_JSON_VALUE})
public class DiscoveryController {

    private final ShippingFacade shipping;

    DiscoveryController(ShippingFacade shipping) {
        this.shipping = shipping;
    }

    @GetMapping
    @Operation(operationId = "discoverApi", tags = "Discovery", summary = "Discover resources and quote registration",
            description = "Follow shipping-methods or shipments. Use register-quote to POST a quote. There is no GET quotes collection.")
    public RepresentationModel<?> root() {
        var register = link(methodOn(QuoteController.class).register(null), ShippingRelations.REGISTER_QUOTE);
        var model = new ActionModel<>(Map.of(),
                link(methodOn(DiscoveryController.class).root(), "self"),
                link(methodOn(DiscoveryController.class).methods(), ShippingRelations.SHIPPING_METHODS),
                link(methodOn(ShipmentController.class).list(null), ShippingRelations.SHIPMENTS));
        model.action(register, HttpMethod.POST, QuoteRequest.class, name -> ActionModel.Field.input());
        return model;
    }

    @GetMapping("/shipping-methods")
    @Operation(operationId = "listShippingMethods", tags = "Shipping Methods", summary = "List supported shipping methods",
            description = "The catalog lists general capabilities. Each quote contains its own eligible options.")
    public EntityModel<Catalog> methods() {
        return new ActionModel<>(new Catalog(shipping.methods().stream().map(Enum::name).toList()),
                link(methodOn(DiscoveryController.class).methods(), "self"),
                link(methodOn(DiscoveryController.class).root(), "up"));
    }

    record Catalog(List<String> methods) {
    }
}
