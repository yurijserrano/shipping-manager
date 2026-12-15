package br.com.yuriserrano.shippingmanager.persistence;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.yuriserrano.shippingmanager.application.ShipmentRepository;
import br.com.yuriserrano.shippingmanager.application.ShippingFacade;
import br.com.yuriserrano.shippingmanager.domain.Shipment;
import br.com.yuriserrano.shippingmanager.domain.ShipmentStatus;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;

class ShipmentPageSnapshotTest extends LifecycleFixtures {

    private static final Optional<ShipmentStatus> FILTER = Optional.of(ShipmentStatus.CREATED);

    @Autowired ShippingFacade facade;
    @MockitoSpyBean ShipmentRepository pages;

    @Test
    @Timeout(30)
    void keepsItemsAndTotalOnOneSnapshotAcrossAnIndependentCommit() {
        var first = createShipment();
        // The spy only coordinates timing. Both queries use the real Spring-managed repository.
        commitAfterList();

        var original = facade.shipments(FILTER, 0, 10);
        assertThat(original.items()).containsExactly(first);
        assertThat(original.total()).isOne();

        var fresh = facade.shipments(FILTER, 0, 10);
        assertThat(fresh.items()).hasSize(2).contains(first);
        assertThat(fresh.total()).isEqualTo(2);
        assertThat(fresh.items()).extracting(Shipment::id).doesNotHaveDuplicates();

        // H2 control: REQUIRED joins this outer transaction, so the count sees the third row.
        var control = new TransactionTemplate(transaction.getTransactionManager());
        control.setReadOnly(true);
        control.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        commitAfterList();
        var split = control.execute(status -> facade.shipments(FILTER, 0, 10));
        assertThat(split.items()).containsExactlyElementsOf(fresh.items());
        assertThat(split.total()).isEqualTo(3);
    }

    private void commitAfterList() {
        doAnswer(call -> {
            var items = call.callRealMethod();
            workers.submit(this::createShipment).get(8, TimeUnit.SECONDS);
            return items;
        }).doCallRealMethod().when(pages).list(FILTER, 0, 10);
    }

    private Shipment createShipment() {
        var quote = PersistenceFixtures.quote();
        quotes.insert(quote);
        return facade.create(quote.id(), ShippingMethod.STANDARD);
    }
}
