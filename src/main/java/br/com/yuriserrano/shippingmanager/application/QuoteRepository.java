package br.com.yuriserrano.shippingmanager.application;

import java.util.Optional;
import java.util.UUID;

import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;

public interface QuoteRepository {

    void insert(ShippingQuote quote);

    Optional<ShippingQuote> findById(UUID id);

    /** Checks usage after locking the quote and holds the lock until the caller's transaction ends. */
    Optional<ShippingQuote> lockForShipment(UUID id);
}
