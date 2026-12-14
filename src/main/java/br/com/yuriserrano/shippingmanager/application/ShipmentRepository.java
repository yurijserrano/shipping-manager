package br.com.yuriserrano.shippingmanager.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;

public interface ShipmentRepository {

    void insert(Shipment shipment);

    Optional<Shipment> findById(UUID id);

    boolean existsById(UUID id);

    long count(Optional<ShipmentStatus> status);

    Optional<Shipment> lockForTransition(UUID id);

    /** Apply a valid successor to a shipment locked by the calling transaction. */
    void applyTransition(Shipment successor);

    /** Newest first, with UUID as a stable tie-breaker. Page numbering starts at zero. */
    List<Shipment> list(Optional<ShipmentStatus> status, int page, int size);
}
