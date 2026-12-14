package br.com.yuriserrano.shippingmanager.application;

import org.junit.jupiter.api.Test;

import static br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException.Reason.CONNECTION_FAILED;
import static org.assertj.core.api.Assertions.assertThat;

class PostalCodeLookupExceptionTest {

    @Test
    void keepsDiagnosticCauseOutOfTheApplicationMessage() {
        var cause = new IllegalStateException("private details");
        var failure = new PostalCodeLookupException(CONNECTION_FAILED, cause);

        assertThat(failure.reason()).isEqualTo(CONNECTION_FAILED);
        assertThat(failure).hasCause(cause).hasMessageNotContaining("private details");
    }
}
