package br.com.yuriserrano.shippingmanager.api;

import java.net.URI;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.yuriserrano.shippingmanager.application.ShippingFacade;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;

@RestController
@RequestMapping(path = ApiConfiguration.ROOT + "/shipments",
        produces = {MediaTypes.HAL_JSON_VALUE, MediaTypes.HAL_FORMS_JSON_VALUE})
public class ShipmentController {

    private final ShippingFacade shipping;
    private final ShipmentAssembler assembler;

    ShipmentController(ShippingFacade shipping, ShipmentAssembler assembler) {
        this.shipping = shipping;
        this.assembler = assembler;
    }

    record Create(@NotNull String quoteId, @NotNull String method) implements ApiRequest {
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<EntityModel<ShipmentAssembler.View>> create(@Valid @RequestBody Create command) {
        var quoteId = ApiRequest.id(command.quoteId());
        var method = ApiRequest.parse(() -> ShippingMethod.valueOf(command.method()));
        var model = assembler.toModel(shipping.create(quoteId, method));
        return ResponseEntity.created(URI.create(model.getRequiredLink("self").getHref())).body(model);
    }

    @GetMapping("/{id}")
    public EntityModel<ShipmentAssembler.View> shipment(@PathVariable String id) {
        return assembler.toModel(shipping.shipment(ApiRequest.id(id)));
    }
}
