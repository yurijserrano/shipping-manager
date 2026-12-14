package br.com.yuriserrano.shippingmanager.domain;

import java.util.List;
import java.util.Objects;

/** Each constant implements the behavior of one state. Only its name is persisted. */
public enum ShipmentStatus {
    CREATED {
        @Override
        List<ShipmentStatus> allowedTransitions() {
            return List.of(DISPATCHED, CANCELLED);
        }
    },
    DISPATCHED {
        @Override
        List<ShipmentStatus> allowedTransitions() {
            return List.of(IN_TRANSIT);
        }
    },
    IN_TRANSIT {
        @Override
        List<ShipmentStatus> allowedTransitions() {
            return List.of(OUT_FOR_DELIVERY);
        }
    },
    OUT_FOR_DELIVERY {
        @Override
        List<ShipmentStatus> allowedTransitions() {
            return List.of(DELIVERED);
        }
    },
    DELIVERED {
        @Override
        List<ShipmentStatus> allowedTransitions() {
            return List.of();
        }
    },
    CANCELLED {
        @Override
        List<ShipmentStatus> allowedTransitions() {
            return List.of();
        }
    };

    abstract List<ShipmentStatus> allowedTransitions();

    final Shipment transition(Shipment current, ShipmentStatus target) {
        Objects.requireNonNull(target, "target");
        if (current.status() != this || !allowedTransitions().contains(target)) {
            throw new InvalidShipmentTransitionException(current.status(), target);
        }
        return new Shipment(current.id(), current.quote(), current.selectedOption(), current.createdAt(), target);
    }
}
