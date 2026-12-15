package br.com.yuriserrano.shippingmanager.persistence;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.application.QuoteRepository;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;

@Repository
class JpaQuoteRepository implements QuoteRepository {

    private final EntityManager entities;
    private final QuoteRows quotes;
    private final ShipmentRows shipments;

    JpaQuoteRepository(EntityManager entities, QuoteRows quotes, ShipmentRows shipments) {
        this.entities = entities;
        this.quotes = quotes;
        this.shipments = shipments;
    }

    @Override
    @Transactional
    public void insert(ShippingQuote quote) {
        if (quote.used()) {
            throw new IllegalArgumentException("Only unused quotes can be registered");
        }
        // Assigned UUIDs must always insert. A merge could replace historical terms.
        entities.persist(new QuoteEntity(quote));
        entities.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ShippingQuote> findById(UUID id) {
        return quotes.findWithOptions(id).map(row -> row.snapshot(shipments.existsByQuoteId(id)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ShippingQuote> lockForShipment(UUID id) {
        Optional<QuoteEntity> locked;
        try {
            locked = quotes.lockById(id);
        } catch (RuntimeException failure) {
            throw RowLock.translate(failure);
        }
        // Usage is a separate read after any wait for the immutable quote row.
        return locked.map(row -> row.snapshot(shipments.existsByQuoteId(id)));
    }
}
