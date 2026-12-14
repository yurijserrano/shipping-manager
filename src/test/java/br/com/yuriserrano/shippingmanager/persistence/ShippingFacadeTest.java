package br.com.yuriserrano.shippingmanager.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import br.com.yuriserrano.shippingmanager.application.ShippingFacade;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.TrackingEvent;

import static br.com.yuriserrano.shippingmanager.application.ShipmentException.Reason.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ShippingFacadeTest extends LifecycleFixtures {

    @Autowired
    ShippingFacade facade;

    @Test
    void coordinatesRegistrationLifecycleAndFilteredPageTotalsWithoutExpandingTransactions() {
        var code = new PostalCode("01001000");
        when(provider.lookup(code)).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return new PostalCodeLocation(code, "São Paulo", BrazilianState.SP, "3550308");
        });
        assertThat(facade.methods()).containsExactly(ShippingMethod.values());
        var filter = Optional.of(ShipmentStatus.CANCELLED);
        long before = facade.shipments(filter, 0, 1).total();
        var quote = facade.register(code, code, PersistenceFixtures.PARCEL);
        var shipment = facade.create(quote.id(), ShippingMethod.STANDARD);
        var cancelled = facade.transition(shipment.id(), ShipmentStatus.CANCELLED);

        assertThat(facade.quote(quote.id()).used()).isTrue();
        assertThat(facade.shipment(shipment.id())).isEqualTo(cancelled);
        assertThat(facade.history(shipment.id())).extracting(TrackingEvent::status)
                .isEqualTo(List.of(ShipmentStatus.CREATED, ShipmentStatus.CANCELLED));
        var page = facade.shipments(filter, 0, 1);
        assertThat(page.items()).hasSize(1);
        assertThat(page.total()).isEqualTo(before + 1);
        assertFailure(() -> facade.create(quote.id(), ShippingMethod.EXPRESS), QUOTE_ALREADY_USED);
        verify(provider).lookup(code);
        verifyNoMoreInteractions(provider);
    }

    @Test
    void distinguishesMissingResources() {
        var id = UUID.randomUUID();
        assertFailure(() -> facade.quote(id), QUOTE_NOT_FOUND);
        assertFailure(() -> facade.shipment(id), SHIPMENT_NOT_FOUND);
        assertFailure(() -> facade.history(id), SHIPMENT_NOT_FOUND);
    }
}
