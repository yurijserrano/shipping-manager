package br.com.yuriserrano.shippingmanager.integration.viacep;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class ViaCepPropertiesTest {
    private static final Duration SECOND = Duration.ofSeconds(1);

    @Test
    void bindsOfficialDefaultsWithoutNetworkAccess() {
        var properties = Binder.get(new MockEnvironment()).bindOrCreate("shipping.viacep", ViaCepProperties.class);
        assertThat(properties.baseUrl()).isEqualTo(URI.create("https://viacep.com.br"));
        assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(5));
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 2147483648L})
    void rejectsTimeoutsOutsideTheSocketRange(long milliseconds) {
        var baseUrl = URI.create("https://example.invalid");
        var invalid = Duration.ofMillis(milliseconds);
        assertThatIllegalArgumentException().isThrownBy(() -> new ViaCepProperties(baseUrl, invalid, SECOND));
        assertThatIllegalArgumentException().isThrownBy(() -> new ViaCepProperties(baseUrl, SECOND, invalid));
    }

    @ParameterizedTest
    @ValueSource(strings = {"relative", "file:///tmp", "https://example.invalid/?query", "https://example.invalid/#part"})
    void rejectsInvalidBaseUrls(String url) {
        assertThatIllegalArgumentException().isThrownBy(() -> new ViaCepProperties(URI.create(url), SECOND, SECOND));
    }
}
