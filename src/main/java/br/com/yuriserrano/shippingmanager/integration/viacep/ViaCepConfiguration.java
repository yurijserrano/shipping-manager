package br.com.yuriserrano.shippingmanager.integration.viacep;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ViaCepProperties.class)
class ViaCepConfiguration {

    @Bean
    ConnectionConfig viaCepConnectionConfig(ViaCepProperties properties) {
        return ConnectionConfig.custom()
                .setConnectTimeout(Timeout.of(properties.connectTimeout()))
                .setSocketTimeout(Timeout.of(properties.readTimeout()))
                .build();
    }

    @Bean
    CloseableHttpClient viaCepHttpClient(ConnectionConfig viaCepConnectionConfig) {
        var manager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(viaCepConnectionConfig)
                .build();
        var requests = RequestConfig.custom()
                .setConnectionRequestTimeout(viaCepConnectionConfig.getConnectTimeout())
                .setResponseTimeout(viaCepConnectionConfig.getSocketTimeout())
                .build();
        return HttpClients.custom()
                .setConnectionManager(manager)
                .setDefaultRequestConfig(requests)
                .disableAutomaticRetries()
                .disableRedirectHandling()
                .disableCookieManagement()
                .build();
    }

    @Bean
    ViaCepAdapter viaCepAdapter(RestClient.Builder builder, ViaCepProperties properties,
                                CloseableHttpClient viaCepHttpClient, JsonMapper mapper) {
        RestClient client = builder.baseUrl(properties.baseUrl().toString())
                .requestFactory(new HttpComponentsClientHttpRequestFactory(viaCepHttpClient))
                .build();
        return new ViaCepAdapter(client, mapper);
    }
}
