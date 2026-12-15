package br.com.yuriserrano.shippingmanager.persistence;

import java.sql.SQLTimeoutException;

import org.hibernate.exception.LockTimeoutException;

import br.com.yuriserrano.shippingmanager.application.ShipmentException;

/** Translate only failures from the two pessimistic lock acquisitions, never flush or commit failures. */
final class RowLock {

    private RowLock() {
    }

    static RuntimeException translate(RuntimeException failure) {
        // A Spring Data proxy can wrap Hibernate's exception before it reaches this adapter.
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof LockTimeoutException lock && lock.getSQLException() instanceof SQLTimeoutException sql
                    && "HYT00".equals(sql.getSQLState()) && sql.getErrorCode() == 50200) {
                return new ShipmentException(ShipmentException.Reason.LOCK_TIMEOUT, failure);
            }
        }
        return failure;
    }
}
