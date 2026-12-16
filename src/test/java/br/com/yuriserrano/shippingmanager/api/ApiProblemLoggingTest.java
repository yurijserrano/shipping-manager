package br.com.yuriserrano.shippingmanager.api;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import br.com.yuriserrano.shippingmanager.application.PostalCodeLookupException;
import br.com.yuriserrano.shippingmanager.application.ShipmentException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiProblemLoggingTest extends ApiFixtures {

    private final Logger logger = (Logger) LoggerFactory.getLogger(ApiProblems.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>();

    @BeforeEach
    void captureErrors() {
        events.start();
        logger.addAppender(events);
    }

    @AfterEach
    void stopCapture() {
        logger.detachAppender(events);
        events.stop();
    }

    @Test
    void logsOneDiagnosticWithoutExposingMessagesOrRequestValues() throws Exception {
        var cause = new IllegalArgumentException("private detail 01001000");
        when(provider.lookup(ORIGIN)).thenThrow(new IllegalStateException("private wrapper", cause));
        var result = mvc.perform(post("/api/v1/quotes").contentType(APPLICATION_JSON).content(QUOTE))
                .andExpect(status().isInternalServerError()).andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("The operation could not be completed."));
        assertThat(body(result).toString()).doesNotContain("private", "01001000", "Exception");
        assertThat(events.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage()).contains("IllegalStateException", "IllegalArgumentException",
                    getClass().getSimpleName()).doesNotContain("private", "01001000", "13010000");
            assertThat(event.getThrowableProxy()).isNull();
        });
    }

    @Test
    void logsInternalShipmentFailuresEvenWhenProblemDetailsAreExcluded() throws Exception {
        String id = register("2").get("id").asString();
        when(clock.instant()).thenReturn(NOW.minusNanos(1));
        mvc.perform(post("/api/v1/shipments").contentType(APPLICATION_JSON).accept(HAL_FORMS_JSON)
                        .content("{\"quoteId\":\"" + id + "\",\"method\":\"STANDARD\"}"))
                .andExpect(status().isInternalServerError()).andExpect(content().bytes(new byte[0]));
        assertThat(events.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.ERROR);
            assertThat(event.getFormattedMessage()).contains("CLOCK_REGRESSION");
        });
    }

    @Test
    void excludesValidationConflictsAndKnownOperationalFailures() throws Exception {
        mvc.perform(post("/api/v1/quotes").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        String id = register("2").get("id").asString();
        create(id, "STANDARD").andExpect(status().isCreated());
        create(id, "STANDARD").andExpect(status().isConflict());
        String available = register("2").get("id").asString();
        when(clock.instant()).thenThrow(new ShipmentException(ShipmentException.Reason.LOCK_TIMEOUT));
        create(available, "STANDARD").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("LOCK_TIMEOUT"));
        when(provider.lookup(ORIGIN))
                .thenThrow(new PostalCodeLookupException(PostalCodeLookupException.Reason.MALFORMED_RESPONSE))
                .thenThrow(new PostalCodeLookupException(PostalCodeLookupException.Reason.UNAVAILABLE));
        mvc.perform(post("/api/v1/quotes").contentType(APPLICATION_JSON).content(QUOTE))
                .andExpect(status().isBadGateway());
        mvc.perform(post("/api/v1/quotes").contentType(APPLICATION_JSON).content(QUOTE))
                .andExpect(status().isServiceUnavailable());
        assertThat(events.list).noneMatch(event -> event.getLevel() == Level.ERROR);
    }
}
