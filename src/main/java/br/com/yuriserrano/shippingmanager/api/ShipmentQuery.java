package br.com.yuriserrano.shippingmanager.api;

import java.util.Optional;
import java.util.Set;

import org.springframework.hateoas.Link;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

record ShipmentQuery(Optional<ShipmentStatus> status, int page, int size) {

    private static final Set<String> PARAMETERS = Set.of("status", "page", "size");

    static ShipmentQuery parse(MultiValueMap<String, String> params) {
        return ApiRequest.parse(() -> {
            if (!PARAMETERS.containsAll(params.keySet())
                    || params.values().stream().anyMatch(values -> values.size() != 1 || values.getFirst() == null)) {
                throw new IllegalArgumentException("Unexpected or repeated parameter");
            }
            var status = Optional.ofNullable(params.getFirst("status")).map(ShipmentStatus::valueOf);
            int page = number(params.getFirst("page"), 0);
            int size = number(params.getFirst("size"), 20);
            if (size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Unsupported page size or offset");
            }
            return new ShipmentQuery(status, page, size);
        });
    }

    private static int number(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        if (!value.matches("[0-9]+")) {
            throw new IllegalArgumentException("Expected an unsigned integer");
        }
        return Integer.parseInt(value);
    }

    Link linkTo(long index, String relation) {
        var base = ApiConfiguration.link(methodOn(ShipmentController.class).list(null), relation);
        var uri = UriComponentsBuilder.fromPath(base.getHref())
                .queryParamIfPresent("status", status.map(Enum::name))
                .queryParam("page", index).queryParam("size", size).build().encode();
        return Link.of(uri.toUriString(), relation);
    }
}
