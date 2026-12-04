package com.elyashevich.communication_ms.repository;

import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.notification.DeliveryStatus;
import com.elyashevich.communication_ms.notification.NotificationChannel;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    boolean existsByEventIdAndChannel(UUID eventId, NotificationChannel channel);

    @Query(value = """
        SELECT * FROM notification_delivery
        WHERE status = 'PENDING' AND next_attempt_at <= now()
        ORDER BY next_attempt_at
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<NotificationDelivery> lockDueDeliveries(int limit);

    @Modifying
    @Query("""
        DELETE FROM NotificationDelivery d
        WHERE d.status <> DeliveryStatus.PENDING
          AND d.createdAt < :before
        """)
    int deleteProcessedBefore(Instant before);

    @Modifying
    @Query("""
        UPDATE NotificationDelivery d
        SET d.status = :status, d.nextAttemptAt = :nextAttemptAt, d.lastError = :lastError, d.sentAt = :sentAt
        WHERE d.id = :id AND d.attempts = :attempts AND d.status = DeliveryStatus.PENDING
        """)
    int updateResult(@Param("id") Long id,
        @Param("status") DeliveryStatus status,
        @Param("nextAttemptAt") Instant nextAttemptAt,
        @Param("lastError") String lastError,
        @Param("sentAt") Instant sentAt,
        @Param("attempts") int attempts);
}
