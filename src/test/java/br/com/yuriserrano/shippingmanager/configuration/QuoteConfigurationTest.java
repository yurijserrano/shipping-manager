package br.com.yuriserrano.shippingmanager.configuration;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import br.com.yuriserrano.shippingmanager.application.PostalCodeProvider;
import br.com.yuriserrano.shippingmanager.application.QuoteService;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import br.com.yuriserrano.shippingmanager.domain.ShippingMethod;
import br.com.yuriserrano.shippingmanager.domain.ShippingOption;
import br.com.yuriserrano.shippingmanager.domain.ShippingPackage;
import br.com.yuriserrano.shippingmanager.domain.pricing.ShippingStrategy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
class QuoteConfigurationTest {

    @MockitoBean(enforceOverride = true)
    private PostalCodeProvider provider;

    @Test
    void wiresTheCatalogAndUtcClockWithoutLookingUpPostalCodesAtStartup(
            @Autowired ApplicationContext context, @Autowired QuoteService service,
            @Autowired List<ShippingStrategy> strategies, @Autowired Clock clock) {
        verifyNoInteractions(provider);
        assertThat(context.getBean(QuoteService.class)).isSameAs(service);
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(strategies).extracting(ShippingStrategy::method)
                .containsExactlyInAnyOrder(ShippingMethod.ECONOMY, ShippingMethod.STANDARD, ShippingMethod.EXPRESS);

        var code = new PostalCode("01001000");
        when(provider.lookup(code)).thenReturn(new PostalCodeLocation(code, "São Paulo", BrazilianState.SP, "3550308"));
        var parcel = new ShippingPackage(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN);

        var quote = service.createQuote(code, code, parcel);

        verify(provider).lookup(code);
        assertThat(quote.options()).extracting(ShippingOption::method)
                .containsExactly(ShippingMethod.ECONOMY, ShippingMethod.STANDARD, ShippingMethod.EXPRESS);
    }
}
