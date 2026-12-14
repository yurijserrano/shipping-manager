package br.com.yuriserrano.shippingmanager.application;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;

@Service
public class QuoteRegistration {

    private final QuoteService engine;
    private final QuoteRepository quotes;

    public QuoteRegistration(QuoteService engine, QuoteRepository quotes) {
        this.engine = engine;
        this.quotes = quotes;
    }

    /** External lookups must finish before the repository opens its write transaction. */
    @Transactional(propagation = Propagation.NEVER)
    public ShippingQuote register(PostalCode origin, PostalCode destination, ShippingPackage parcel) {
        ShippingQuote quote = engine.createQuote(origin, destination, parcel);
        quotes.insert(quote);
        return quote;
    }

    public Optional<ShippingQuote> findById(UUID id) {
        return quotes.findById(id);
    }
}
