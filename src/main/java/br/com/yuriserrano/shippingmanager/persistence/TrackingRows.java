package br.com.yuriserrano.shippingmanager.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.data.repository.Repository;

interface TrackingRows extends Repository<TrackingEntity, Long> {

    TrackingEntity save(TrackingEntity event);

    List<TrackingEntity> findByShipmentIdOrderByOccurredAtAscEventOrderAsc(UUID shipmentId);
}
