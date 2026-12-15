package br.com.yuriserrano.shippingmanager.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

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
        String id = view.id().toString();
        var model = new ActionModel<>(view,
                link(methodOn(ShipmentController.class).shipment(id), "self"),
                link(methodOn(ShipmentController.class).tracking(id), "tracking"),
                link(methodOn(QuoteController.class).quote(view.quoteId().toString()), "quote"));
        var choices = shipment.allowedTransitions().stream().map(Enum::name).toList();
        if (!choices.isEmpty()) {
            var target = link(methodOn(ShipmentController.class).transition(id, null), "change-status");
            model.action(target, HttpMethod.PATCH, ShipmentController.Transition.class,
                    name -> ActionModel.Field.choice(choices));
        }
        return model;
    }

    EntityModel<History> history(UUID id, List<TrackingEvent> events) {
        var history = events.stream().map(event -> new Event(event.status().name(), event.occurredAt())).toList();
        return EntityModel.of(new History(id, history),
                link(methodOn(ShipmentController.class).tracking(id.toString()), "self"),
                link(methodOn(ShipmentController.class).shipment(id.toString()), "shipment"));
    }

    record History(UUID shipmentId, List<Event> events) {
    }

    record Event(String status, Instant occurredAt) {
    }

    record View(UUID id, UUID quoteId, String method, BigDecimal price, String currency,
                int estimatedBusinessDays, String status, Instant createdAt) {
    }
}
