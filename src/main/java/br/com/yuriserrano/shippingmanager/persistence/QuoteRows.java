package br.com.yuriserrano.shippingmanager.persistence;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface QuoteRows extends Repository<QuoteEntity, UUID> {

    @Query("select q from QuoteEntity q left join fetch q.options where q.id = :id")
    Optional<QuoteEntity> findWithOptions(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from QuoteEntity q where q.id = :id")
    Optional<QuoteEntity> lockById(UUID id);
}
