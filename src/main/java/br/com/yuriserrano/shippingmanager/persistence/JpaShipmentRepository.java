package br.com.yuriserrano.shippingmanager.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.application.ShipmentRepository;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;

@Repository
class JpaShipmentRepository implements ShipmentRepository {

    private final EntityManager entities;
    private final ShipmentRows shipments;
    private final QuoteRows quotes;

    JpaShipmentRepository(EntityManager entities, ShipmentRows shipments, QuoteRows quotes) {
        this.entities = entities;
        this.shipments = shipments;
        this.quotes = quotes;
    }

    @Override
    @Transactional
    public void insert(Shipment shipment) {
        var original = quotes.findWithOptions(shipment.quote().id())
                .orElseThrow(() -> new DataIntegrityViolationException("Unknown shipment quote"));
        if (!original.snapshot(true).equals(shipment.quote())) {
            throw new DataIntegrityViolationException("Shipment terms differ from the stored quote");
        }
        entities.persist(new ShipmentEntity(shipment, original));
        entities.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Shipment> findById(UUID id) {
        return shipments.findWithTerms(List.of(id)).stream().findFirst().map(ShipmentEntity::snapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsById(UUID id) {
        return shipments.existsById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public long count(Optional<ShipmentStatus> status) {
        return status.map(value -> shipments.countByStatus(value.name())).orElseGet(shipments::count);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Shipment> lockForTransition(UUID id) {
        var row = entities.find(ShipmentEntity.class, id);
        if (row == null) {
            return Optional.empty();
        }
        // Refresh under the row lock even if this transaction previously loaded an older status.
        try {
            entities.refresh(row, LockModeType.PESSIMISTIC_WRITE);
        } catch (RuntimeException failure) {
            throw RowLock.translate(failure);
        }
        return Optional.of(row.snapshot());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void applyTransition(Shipment successor) {
        var row = entities.find(ShipmentEntity.class, successor.id());
        if (row == null || entities.getLockMode(row) != LockModeType.PESSIMISTIC_WRITE) {
            throw new IllegalStateException("Shipment must be locked before a transition");
        }
        row.applyTransition(successor);
        entities.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Shipment> list(Optional<ShipmentStatus> status, int page, int size) {
        // Page root IDs first so the collection fetch neither truncates options nor pages in memory.
        var request = PageRequest.of(page, size);
        var ids = status.map(value -> shipments.idsForStatus(value.name(), request))
                .orElseGet(() -> shipments.ids(request));
        if (ids.isEmpty()) {
            return List.of();
        }
        return shipments.findWithTerms(ids).stream().map(ShipmentEntity::snapshot).toList();
    }
}
