package br.com.yuriserrano.shippingmanager.persistence;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface QuoteRows extends Repository<QuoteEntity, UUID> {

    @Query("select q from QuoteEntity q left join fetch q.options where q.id = :id")
    Optional<QuoteEntity> findWithOptions(UUID id);
}
