package br.com.yuriserrano.shippingmanager.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.ShippingQuote;
import br.com.yuriserrano.shippingmanager.domain.ShippingZone;

@Entity
@Table(name = "shipping_quote")
class QuoteEntity {

    @Id
    private UUID id;
    private String origin;
    private String destination;
    private String zone;
    private String actualWeightKg;
    private String lengthCm;
    private String widthCm;
    private String heightCm;
    @Column(secondPrecision = 9)
    private Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "shipping_option", joinColumns = @JoinColumn(name = "quote_id"))
    private List<OptionValue> options;

    protected QuoteEntity() {
    }

    QuoteEntity(ShippingQuote quote) {
        id = quote.id();
        origin = quote.origin().digits();
        destination = quote.destination().digits();
        zone = quote.zone().name();
        ShippingPackage parcel = quote.shippingPackage();
        actualWeightKg = parcel.actualWeightKg().toString();
        lengthCm = parcel.lengthCm().toString();
        widthCm = parcel.widthCm().toString();
        heightCm = parcel.heightCm().toString();
        createdAt = quote.createdAt();
        options = quote.options().stream().map(OptionValue::new).toList();
    }

    ShippingQuote snapshot(boolean used) {
        var parcel = new ShippingPackage(new BigDecimal(actualWeightKg), new BigDecimal(lengthCm),
                new BigDecimal(widthCm), new BigDecimal(heightCm));
        var terms = options.stream().map(OptionValue::snapshot)
                .sorted(Comparator.comparing(ShippingOption::method)).toList();
        return new ShippingQuote(id, new PostalCode(origin), new PostalCode(destination),
                ShippingZone.valueOf(zone), parcel, terms, createdAt, used);
    }
}
