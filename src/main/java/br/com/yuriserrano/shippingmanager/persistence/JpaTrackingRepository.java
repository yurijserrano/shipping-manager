package br.com.yuriserrano.shippingmanager.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.application.TrackingRepository;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

@Repository
class JpaTrackingRepository implements TrackingRepository {

    private final TrackingRows events;

    JpaTrackingRepository(TrackingRows events) {
        this.events = events;
    }

    @Override
    @Transactional
    public void append(TrackingEvent event) {
        events.save(new TrackingEntity(event));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrackingEvent> history(UUID shipmentId) {
        return events.findByShipmentIdOrderByOccurredAtAscEventOrderAsc(shipmentId)
                .stream().map(TrackingEntity::snapshot).toList();
    }
}
