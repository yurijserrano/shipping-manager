package br.com.yuriserrano.shippingmanager.application;

import java.util.List;
import java.util.UUID;

import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

public interface TrackingRepository {

    void append(TrackingEvent event);

    /** Chronological history with equal instants in insertion order. */
    List<TrackingEvent> history(UUID shipmentId);
}
