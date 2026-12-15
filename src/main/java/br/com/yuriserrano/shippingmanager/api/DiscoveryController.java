package br.com.yuriserrano.shippingmanager.api;

import java.util.List;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.hateoas.RepresentationModel;
import org.springframework.hateoas.mediatype.Affordances;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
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
    public RepresentationModel<?> root() {
        var register = link(methodOn(QuoteController.class).register(null), "register-quote");
        return new RepresentationModel<>().add(
                link(methodOn(DiscoveryController.class).root(), "self"),
                link(methodOn(DiscoveryController.class).methods(), "shipping-methods"),
                link(methodOn(ShipmentController.class).list(null), "shipments"),
                Affordances.of(register).afford(HttpMethod.POST).withName(register.getRel().value())
                        .withInput(QuoteRequest.class).withInputMediaType(MediaType.APPLICATION_JSON).toLink());
    }

    @GetMapping("/shipping-methods")
    public EntityModel<Catalog> methods() {
        return EntityModel.of(new Catalog(shipping.methods().stream().map(Enum::name).toList()),
                link(methodOn(DiscoveryController.class).methods(), "self"),
                link(methodOn(DiscoveryController.class).root(), "up"));
    }

    record Catalog(List<String> methods) {
    }
}
