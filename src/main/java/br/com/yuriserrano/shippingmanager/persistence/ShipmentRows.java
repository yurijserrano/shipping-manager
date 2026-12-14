package br.com.yuriserrano.shippingmanager.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface ShipmentRows extends Repository<ShipmentEntity, UUID> {

    boolean existsByQuoteId(UUID quoteId);

    boolean existsById(UUID id);

    long count();

    long countByStatus(String status);

    @Query("select s.id from ShipmentEntity s order by s.createdAt desc, s.id")
    List<UUID> ids(Pageable page);

    @Query("select s.id from ShipmentEntity s where s.status = :status order by s.createdAt desc, s.id")
    List<UUID> idsForStatus(String status, Pageable page);

    @Query("""
            select s from ShipmentEntity s join fetch s.quote q left join fetch q.options
            where s.id in :ids order by s.createdAt desc, s.id
            """)
    List<ShipmentEntity> findWithTerms(List<UUID> ids);
}
