package br.com.yuriserrano.shippingmanager.api;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.hateoas.MediaTypes.HAL_FORMS_JSON;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Timeout(30)
class LockTimeoutApiTest extends ApiFixtures {

    @Autowired DataSource dataSource;

    @Test
    void leavesTheQuoteAvailableAndCreatesNothingWhileLocked() throws Exception {
        assertThat(jdbc.queryForObject("select lock_timeout()", Integer.class)).isEqualTo(2000);
        String id = register("2").get("id").asString();
        int events = jdbc.queryForObject("select count(*) from tracking_event", Integer.class);
        try (Connection holder = dataSource.getConnection()) {
            lock(holder, "select id from shipping_quote where id = ? for update", id);
            try {
                expectTimeout(create(id, "STANDARD"), "/api/v1/shipments");
                assertThat(jdbc.queryForObject("select count(*) from shipment where quote_id = ?", Integer.class, id))
                        .isZero();
                assertThat(jdbc.queryForObject("select count(*) from tracking_event", Integer.class)).isEqualTo(events);
            } finally {
                holder.rollback();
            }
        }
        create(id, "STANDARD").andExpect(status().isCreated());
        create(id, "STANDARD").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("QUOTE_ALREADY_USED"));
    }

    @Test
    void preservesStatusAndHistoryAndRespectsProblemNegotiation() throws Exception {
        String id = newShipment().get("id").asString();
        String uri = "/api/v1/shipments/" + id + "/status";
        try (Connection holder = dataSource.getConnection()) {
            lock(holder, "select id from shipment where id = ? for update", id);
            try {
                expectTimeout(dispatch(uri, true), uri);
                dispatch(uri, false).andExpect(status().isServiceUnavailable())
                        .andExpect(header().doesNotExist("Retry-After")).andExpect(content().bytes(new byte[0]));
                assertThat(jdbc.queryForObject("select status from shipment where id = ?", String.class, id))
                        .isEqualTo("CREATED");
                assertThat(history(id)).containsExactly("CREATED");
            } finally {
                holder.rollback();
            }
        }
        dispatch(uri, true).andExpect(status().isOk());
        dispatch(uri, true).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
        assertThat(history(id)).containsExactly("CREATED", "DISPATCHED");
    }

    @Test
    void doesNotTreatUnrelatedStorageFailuresAsTemporary() throws Exception {
        String id = register("2").get("id").asString();
        when(clock.instant()).thenThrow(new CannotAcquireLockException("private SQL", new SQLException("secret", "40001")));
        create(id, "STANDARD").andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(header().doesNotExist("Retry-After"));
    }

    private List<String> history(String id) {
        return jdbc.queryForList("select status from tracking_event where shipment_id = ? order by event_order",
                String.class, id);
    }

    private ResultActions dispatch(String uri, boolean acceptsProblem) throws Exception {
        var request = patch(uri).contentType(APPLICATION_JSON).content("{\"status\":\"DISPATCHED\"}");
        return mvc.perform(acceptsProblem ? request.accept(HAL_FORMS_JSON, APPLICATION_PROBLEM_JSON)
                : request.accept(HAL_FORMS_JSON));
    }

    private void lock(Connection holder, String sql, String id) throws SQLException {
        // This connection is not Spring-bound. Closing the cursor retains the row lock until rollback.
        holder.setAutoCommit(false);
        try (var statement = holder.prepareStatement(sql)) {
            statement.setObject(1, UUID.fromString(id));
            try (var rows = statement.executeQuery()) {
                assertThat(rows.next()).isTrue();
            }
        }
    }

    private void expectTimeout(ResultActions result, String uri) throws Exception {
        assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("SQL", "Hibernate", "Exception", "50200", "HYT00", "select ");
        result.andExpect(status().isServiceUnavailable()).andExpect(header().doesNotExist("Retry-After"))
                .andExpect(content().contentType(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:shipping-manager:problem:LOCK_TIMEOUT"))
                .andExpect(jsonPath("$.status").value(503)).andExpect(jsonPath("$.code").value("LOCK_TIMEOUT"))
                .andExpect(jsonPath("$.instance").value(uri))
                .andExpect(jsonPath("$.detail").value("Temporary contention prevented the operation."));
    }
}
