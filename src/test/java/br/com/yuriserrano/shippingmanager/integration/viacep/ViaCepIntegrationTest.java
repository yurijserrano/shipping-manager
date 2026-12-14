package br.com.yuriserrano.shippingmanager.integration.viacep;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;
import br.com.yuriserrano.shippingmanager.application.PostalCodeProvider;
import br.com.yuriserrano.shippingmanager.domain.BrazilianState;
import br.com.yuriserrano.shippingmanager.domain.PostalCode;
import br.com.yuriserrano.shippingmanager.domain.PostalCodeLocation;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.config.Configurable;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.RESPONSE_TIMEOUT;
import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.UNAVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = {
        "shipping.viacep.connect-timeout=1500ms",
        "shipping.viacep.read-timeout=750ms"
})
class ViaCepIntegrationTest {
    private static final AtomicInteger REQUESTS = new AtomicInteger();
    private static final CountDownLatch RELEASE_BODY = new CountDownLatch(1);
    private static final CountDownLatch PARTIAL_BODY_SENT = new CountDownLatch(1);
    private static HttpServer server;

    @DynamicPropertySource
    static void localProvider(DynamicPropertyRegistry properties) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                REQUESTS.incrementAndGet();
                String path = exchange.getRequestURI().getPath();
                if (path.equals("/ws/99999999/json/")) {
                    exchange.sendResponseHeaders(503, -1);
                    return;
                }
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(200, 0);
                if (path.equals("/ws/13010000/json/")) {
                    exchange.getResponseBody().write('{');
                    exchange.getResponseBody().flush();
                    PARTIAL_BODY_SENT.countDown();
                    RELEASE_BODY.await(10, TimeUnit.SECONDS);
                } else {
                    exchange.getResponseBody().write("""
                            {"cep":"01001-000","localidade":"São Paulo","uf":"SP","ibge":"3550308"}
                            """.getBytes(StandardCharsets.UTF_8));
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        properties.add("shipping.viacep.base-url", () -> "http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @Test
    void appliesBoundTimeoutsToTheTransport(@Autowired ConnectionConfig connection,
                                           @Autowired CloseableHttpClient client) {
        assertThat(connection.getConnectTimeout().toMilliseconds()).isEqualTo(1500);
        assertThat(connection.getSocketTimeout().toMilliseconds()).isEqualTo(750);
        var requests = ((Configurable) client).getConfig();
        assertThat(requests.getResponseTimeout().toMilliseconds()).isEqualTo(750);
        assertThat(requests.getConnectionRequestTimeout().toMilliseconds()).isEqualTo(1500);
    }

    @Test
    void startsWithoutLookupsAndUsesOnlyTheConfiguredServer(@Autowired PostalCodeProvider provider) {
        assertThat(REQUESTS.get()).isZero();
        var cep = new PostalCode("01001000");
        assertThat(provider.lookup(cep)).isEqualTo(new PostalCodeLocation(cep, "São Paulo", BrazilianState.SP, "3550308"));
        var unavailable = assertThrows(PostalCodeLookupException.class,
                () -> provider.lookup(new PostalCode("99999999")));
        assertThat(unavailable.reason()).isEqualTo(UNAVAILABLE);
        assertThat(REQUESTS.get()).isEqualTo(2);

        try {
            var failure = assertThrows(PostalCodeLookupException.class,
                    () -> provider.lookup(new PostalCode("13010000")));
            assertThat(PARTIAL_BODY_SENT.getCount()).isZero();
            assertThat(failure.reason()).isEqualTo(RESPONSE_TIMEOUT);
            assertThat(failure).hasRootCauseInstanceOf(SocketTimeoutException.class);
            assertThat(REQUESTS.get()).isEqualTo(3);
        } finally {
            RELEASE_BODY.countDown();
        }
    }
}
