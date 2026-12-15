package br.com.yuriserrano.shippingmanager.persistence;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;

import org.hibernate.exception.LockTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

import static org.assertj.core.api.Assertions.assertThat;

class RowLockTest {

    @Test
    void preservesUnrecognizedFailuresEvenWhenSomeTimeoutSignalsMatch() {
        var generic = new CannotAcquireLockException("lock", new SQLTimeoutException("timeout", "HYT00", 50200));
        assertThat(RowLock.translate(generic)).isSameAs(generic);
        unchanged(new SQLTimeoutException("different code", "HYT00", 57014));
        unchanged(new SQLTimeoutException("different state", "40001", 50200));
        unchanged(new SQLException("different exception", "HYT00", 50200));
    }

    private void unchanged(SQLException cause) {
        var failure = new LockTimeoutException("lock", cause);
        assertThat(RowLock.translate(failure)).isSameAs(failure);
    }
}
