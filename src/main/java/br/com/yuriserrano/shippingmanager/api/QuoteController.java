package br.com.yuriserrano.shippingmanager.api;

import java.net.URI;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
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
import br.com.yuriserrano.shippingmanager.domain.PostalCode;

@RestController
@RequestMapping(path = ApiConfiguration.ROOT + "/quotes",
        produces = {MediaTypes.HAL_JSON_VALUE, MediaTypes.HAL_FORMS_JSON_VALUE})
public class QuoteController {

    private final ShippingFacade shipping;
    private final QuoteAssembler assembler;

    QuoteController(ShippingFacade shipping, QuoteAssembler assembler) {
        this.shipping = shipping;
        this.assembler = assembler;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "registerQuote", tags = "Quotes", summary = "Register a quote for one package",
            description = "Resolves Brazilian postal codes through ViaCEP. Each successful POST creates a new 24-hour quote.")
    public ResponseEntity<EntityModel<QuoteAssembler.Quote>> register(@Valid @RequestBody QuoteRequest command) {
        var origin = ApiRequest.parse("origin", () -> new PostalCode(command.origin()));
        var destination = ApiRequest.parse("destination", () -> new PostalCode(command.destination()));
        var parcel = ApiRequest.parse(command::parcel);
        var model = assembler.toModel(shipping.register(origin, destination, parcel));
        return ResponseEntity.created(URI.create(model.getRequiredLink("self").getHref())).body(model);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getQuote", tags = "Quotes", summary = "Read a historical quote",
            description = "Prices and estimates are preserved after expiry or use. Only available quotes offer create-shipment.")
    public EntityModel<QuoteAssembler.Quote> quote(@PathVariable String id) {
        return assembler.toModel(shipping.quote(ApiRequest.id(id)));
    }
}
