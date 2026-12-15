package br.com.yuriserrano.shippingmanager.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.LinkRelation;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.hateoas.server.core.EmbeddedWrapper;
import org.springframework.hateoas.server.core.EmbeddedWrappers;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import br.com.yuriserrano.shippingmanager.application.ShippingFacade.ShipmentPage;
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
                link(methodOn(ShipmentController.class).tracking(id), ShippingRelations.TRACKING),
                link(methodOn(ShipmentController.class).list(null), "collection"),
                link(methodOn(QuoteController.class).quote(view.quoteId().toString()), ShippingRelations.QUOTE));
        var choices = shipment.allowedTransitions().stream().map(Enum::name).toList();
        if (!choices.isEmpty()) {
            var target = link(methodOn(ShipmentController.class).transition(id, null), ShippingRelations.CHANGE_STATUS);
            model.action(target, HttpMethod.PATCH, ShipmentController.Transition.class,
                    name -> ActionModel.Field.choice(choices));
        }
        return model;
    }

    PagedModel<EmbeddedWrapper> page(ShipmentPage result, ShipmentQuery query) {
        var items = result.items().stream().map(this::toModel).toList();
        var embedded = new EmbeddedWrappers(true).wrap(items, LinkRelation.of(ShippingRelations.SHIPMENTS));
        var metadata = new PagedModel.PageMetadata(query.size(), query.page(), result.total());
        var model = new Page(embedded, metadata);
        long last = Math.max(0, metadata.getTotalPages() - 1);
        model.add(query.linkTo(query.page(), "self"), query.linkTo(0, "first"), query.linkTo(last, "last"));
        if (query.page() > 0 && query.page() <= metadata.getTotalPages()) {
            model.add(query.linkTo(query.page() - 1, "prev"));
        }
        if (query.page() < last) {
            model.add(query.linkTo(query.page() + 1L, "next"));
        }
        return model;
    }

    static final class Page extends PagedModel<EmbeddedWrapper> {
        Page(EmbeddedWrapper shipments, PageMetadata metadata) {
            super(List.of(shipments), metadata);
        }

        public Map<String, ActionModel.Template> templates() {
            return ActionModel.readOnly(getRequiredLink("self"));
        }
    }

    EntityModel<History> history(UUID id, List<TrackingEvent> events) {
        var history = events.stream().map(event -> new Event(event.status().name(), event.occurredAt())).toList();
        return new ActionModel<>(new History(id, history),
                link(methodOn(ShipmentController.class).tracking(id.toString()), "self"),
                link(methodOn(ShipmentController.class).shipment(id.toString()), ShippingRelations.SHIPMENT));
    }

    record History(UUID shipmentId, List<Event> events) {
    }

    record Event(String status, Instant occurredAt) {
    }

    record View(UUID id, UUID quoteId, String method, BigDecimal price, String currency,
                int estimatedBusinessDays, String status, Instant createdAt) {
    }
}
