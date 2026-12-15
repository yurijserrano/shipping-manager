package br.com.yuriserrano.shippingmanager.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.stereotype.Component;

import br.com.yuriserrano.shippingmanager.domain.Shipment;

import static br.com.yuriserrano.shippingmanager.api.ApiConfiguration.link;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@Component
class ShipmentAssembler implements RepresentationModelAssembler<Shipment, EntityModel<ShipmentAssembler.View>> {

    @Override
    public EntityModel<View> toModel(Shipment shipment) {
        var terms = shipment.selectedOption();
        var view = new View(shipment.id(), shipment.quote().id(), terms.method().name(), terms.price(),
                terms.currency().getCurrencyCode(), terms.estimatedBusinessDays(), shipment.status().name(),
                shipment.createdAt());
        return EntityModel.of(view,
                link(methodOn(ShipmentController.class).shipment(view.id().toString()), "self"),
                link(methodOn(QuoteController.class).quote(view.quoteId().toString()), "quote"));
    }

    record View(UUID id, UUID quoteId, String method, BigDecimal price, String currency,
                int estimatedBusinessDays, String status, Instant createdAt) {
    }
}
