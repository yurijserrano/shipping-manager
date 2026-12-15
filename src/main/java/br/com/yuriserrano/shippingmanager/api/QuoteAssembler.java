package br.com.yuriserrano.shippingmanager.api;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.server.RepresentationModelAssembler;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;

import static br.com.yuriserrano.shippingmanager.api.ApiConfiguration.link;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

@Component
class QuoteAssembler implements RepresentationModelAssembler<ShippingQuote, EntityModel<QuoteAssembler.Quote>> {

    private final Clock clock;

    QuoteAssembler(Clock clock) {
        this.clock = clock;
    }

    @Override
    public EntityModel<Quote> toModel(ShippingQuote quote) {
        var parcel = quote.shippingPackage();
        var options = quote.options().stream().map(option -> new Option(option.method().name(), option.price(),
                option.currency().getCurrencyCode(), option.estimatedBusinessDays())).toList();
        var view = new Quote(quote.id(), quote.origin().digits(), quote.destination().digits(), quote.zone().name(),
                parcel.actualWeightKg(), parcel.lengthCm(), parcel.widthCm(), parcel.heightCm(),
                quote.chargeableWeightKg(), options, quote.createdAt(), quote.expiresAt(), quote.used(),
                quote.canCreateShipmentAt(clock.instant()));
        var model = new ActionModel<>(view,
                link(methodOn(QuoteController.class).quote(view.id().toString()), "self"),
                link(methodOn(DiscoveryController.class).root(), ShippingRelations.ROOT));
        if (view.available()) {
            var create = link(methodOn(ShipmentController.class).create(null), ShippingRelations.CREATE_SHIPMENT);
            model.action(create, HttpMethod.POST, ShipmentController.Create.class,
                    name -> switch (name) {
                        case "quoteId" -> ActionModel.Field.fixed(view.id().toString());
                        case "method" -> ActionModel.Field.choice(options.stream().map(Option::method).toList());
                        default -> throw new IllegalStateException("Unknown shipment input");
                    });
        }
        return model;
    }

    record Quote(UUID id, String origin, String destination, String zone,
                 BigDecimal actualWeightKg, BigDecimal lengthCm, BigDecimal widthCm, BigDecimal heightCm,
                 BigDecimal chargeableWeightKg, List<Option> options, Instant createdAt, Instant expiresAt,
                 boolean used, boolean available) {
    }

    record Option(String method, BigDecimal price, String currency, int estimatedBusinessDays) {
    }
}
