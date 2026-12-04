package com.elyashevich.communication_ms.repository;

import com.elyashevich.communication_ms.model.AuditLog;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    boolean existsByEventId(UUID eventId);
}
