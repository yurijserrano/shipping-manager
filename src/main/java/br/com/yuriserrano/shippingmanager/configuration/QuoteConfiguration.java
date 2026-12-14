package br.com.yuriserrano.shippingmanager.configuration;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.yuriserrano.shippingmanager.domain.pricing.EconomyShippingStrategy;
import br.com.yuriserrano.shippingmanager.domain.pricing.ExpressShippingStrategy;
import br.com.yuriserrano.shippingmanager.domain.pricing.ShippingStrategies;
import br.com.yuriserrano.shippingmanager.domain.pricing.ShippingStrategy;
import br.com.yuriserrano.shippingmanager.domain.pricing.StandardShippingStrategy;

@Configuration(proxyBeanMethods = false)
class QuoteConfiguration {

    @Bean
    EconomyShippingStrategy economyShippingStrategy() {
        return new EconomyShippingStrategy();
    }

    @Bean
    StandardShippingStrategy standardShippingStrategy() {
        return new StandardShippingStrategy();
    }

    @Bean
    ExpressShippingStrategy expressShippingStrategy() {
        return new ExpressShippingStrategy();
    }

    @Bean
    ShippingStrategies shippingStrategies(List<ShippingStrategy> strategies) {
        return new ShippingStrategies(strategies);
    }
}
