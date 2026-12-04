package com.elyashevich.property_ms.repository;

import com.elyashevich.property_ms.model.Property;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface PropertyRepository extends JpaRepository<Property, UUID>, JpaSpecificationExecutor<Property> {

    Optional<Property> findByIdAndDeletedAtIsNull(UUID id);

    @Query("select p.version from Property p where p.id = :id and p.deletedAt is null")
    Optional<Long> findActiveVersion(UUID id);
}
