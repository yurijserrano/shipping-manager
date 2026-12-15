package br.com.yuriserrano.shippingmanager.api;

import java.net.URI;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.hateoas.EntityModel;
import org.springframework.hateoas.MediaTypes;
import org.springframework.hateoas.PagedModel;
import org.springframework.hateoas.server.core.EmbeddedWrapper;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.yuriserrano.shippingmanager.application.ShippingFacade;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;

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

    @GetMapping
    @Operation(operationId = "listShipments", tags = "Shipments", summary = "Browse shipments by status",
            description = """
                    Newest creation time first, then UUID ascending. Empty, repeated or unknown parameters and
                    offsets above 2147483647 are invalid. Out-of-range pages return 200 with an empty array and
                    actual totals. Links preserve status and size. Concurrent changes may affect subsequent pages.
                    """)
    public PagedModel<EmbeddedWrapper> list(@RequestParam MultiValueMap<String, String> params) {
        var query = ShipmentQuery.parse(params);
        return assembler.page(shipping.shipments(query.status(), query.page(), query.size()), query);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "createShipment", tags = "Shipments", summary = "Consume a quote and create a shipment",
            description = """
                    Supply an existing, unused, unexpired quote and one of its historical methods. The server
                    assigns the UUID, timestamp, CREATED status and initial event and copies the price and estimate.
                    Single use prevents duplicate shipments, even after cancellation. POST is not idempotent.
                    """)
    public ResponseEntity<EntityModel<ShipmentAssembler.View>> create(@Valid @RequestBody Create command) {
        var quoteId = ApiRequest.id("quoteId", command.quoteId());
        var method = ApiRequest.parse("method", () -> ShippingMethod.valueOf(command.method()));
        var model = assembler.toModel(shipping.create(quoteId, method));
        return ResponseEntity.created(URI.create(model.getRequiredLink("self").getHref())).body(model);
    }

    @GetMapping("/{id}")
    @Operation(operationId = "getShipment", tags = "Shipments", summary = "Read a shipment and its contracted terms",
            description = "Follow quote for the original snapshot or tracking for the committed event history.")
    public EntityModel<ShipmentAssembler.View> shipment(@PathVariable String id) {
        return assembler.toModel(shipping.shipment(ApiRequest.id(id)));
    }

    record Transition(@NotNull String status) implements ApiRequest {
    }

    @PatchMapping(path = "/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "transitionShipment", tags = "Shipments", summary = "Advance or cancel a shipment",
            description = """
                    Send a single JSON status command. JSON Patch and Merge Patch are unsupported.
                    CREATED allows DISPATCHED or CANCELLED. DISPATCHED allows IN_TRANSIT, then OUT_FOR_DELIVERY,
                    then DELIVERED. DELIVERED and CANCELLED are terminal. Follow change-status in HAL-FORMS
                    for current choices. Invalid or repeated transitions return 409 without appending an event.
                    """)
    public EntityModel<ShipmentAssembler.View> transition(@PathVariable String id,
                                                         @Valid @RequestBody Transition command) {
        var target = ApiRequest.parse("status", () -> ShipmentStatus.valueOf(command.status()));
        return assembler.toModel(shipping.transition(ApiRequest.id(id), target));
    }

    @GetMapping("/{id}/tracking")
    @Operation(operationId = "getTracking", tags = "Tracking", summary = "Read the shipment event history",
            description = "Immutable events in chronological order. Equal instants preserve insertion order.")
    public EntityModel<ShipmentAssembler.History> tracking(@PathVariable String id) {
        var shipmentId = ApiRequest.id(id);
        return assembler.history(shipmentId, shipping.history(shipmentId));
    }
}
