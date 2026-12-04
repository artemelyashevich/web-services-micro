package com.elyashevich.communication_ms.notification.dispatch;

import com.elyashevich.communication_ms.configuration.ApplicationProperties;
import com.elyashevich.communication_ms.configuration.AsyncConfiguration;
import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.notification.DeliveryStatus;
import com.elyashevich.communication_ms.notification.NotificationChannel;
import com.elyashevich.communication_ms.notification.sender.NotificationSender;
import com.elyashevich.communication_ms.repository.NotificationDeliveryRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Component
public class NotificationDispatcher {

    private final NotificationDeliveryRepository deliveryRepository;
    private final ApplicationProperties.Notification properties;
    private final TransactionTemplate transactionTemplate;
    private final Map<NotificationChannel, NotificationSender> senders;
    private final Executor sendExecutor;

    public NotificationDispatcher(NotificationDeliveryRepository deliveryRepository,
        ApplicationProperties applicationProperties,
        PlatformTransactionManager transactionManager,
        List<NotificationSender> senders,
        @Qualifier(AsyncConfiguration.NOTIFICATION_SEND_EXECUTOR) Executor sendExecutor) {
        this.deliveryRepository = deliveryRepository;
        this.properties = applicationProperties.getNotification();
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.senders = senders.stream()
            .collect(Collectors.toMap(NotificationSender::getChannel, Function.identity()));
        this.sendExecutor = sendExecutor;
    }

    @Scheduled(fixedDelayString = "${app.notification.dispatch-delay:2s}")
    public void dispatch() {
        List<NotificationDelivery> deliveries;
        do {
            deliveries = claimDueDeliveries();
            CompletableFuture.allOf(deliveries.stream()
                .map(delivery -> CompletableFuture.runAsync(() -> {
                    deliver(delivery);
                    saveResult(delivery);
                }, sendExecutor))
                .toArray(CompletableFuture[]::new)).join();
        } while (deliveries.size() == properties.getBatchSize());
    }

    private List<NotificationDelivery> claimDueDeliveries() {
        List<NotificationDelivery> claimed = transactionTemplate.execute(status -> {
            List<NotificationDelivery> due = deliveryRepository.lockDueDeliveries(properties.getBatchSize());
            Instant leaseUntil = Instant.now().plus(properties.getLeaseDuration());
            due.forEach(delivery -> {
                delivery.setAttempts(delivery.getAttempts() + 1);
                delivery.setNextAttemptAt(leaseUntil);
            });
            return due;
        });
        return claimed == null ? List.of() : claimed;
    }

    private void saveResult(NotificationDelivery delivery) {
        transactionTemplate.execute(status -> deliveryRepository.updateResult(
            delivery.getId(),
            delivery.getStatus(),
            delivery.getNextAttemptAt(),
            delivery.getLastError(),
            delivery.getSentAt(),
            delivery.getAttempts()));
    }

    @Scheduled(fixedDelayString = "${app.notification.cleanup-delay:1h}")
    public void cleanup() {
        Instant before = Instant.now().minus(properties.getRetention());
        Integer deleted = transactionTemplate.execute(status -> deliveryRepository.deleteProcessedBefore(before));
        if (deleted != null && deleted > 0) {
            log.info("Deleted {} processed notification deliveries older than {}", deleted, before);
        }
    }

    private void deliver(NotificationDelivery delivery) {
        if (delivery.getExpiresAt() != null && !delivery.getExpiresAt().isAfter(Instant.now())) {
            delivery.setStatus(DeliveryStatus.FAILED);
            delivery.setLastError("Notification expired before delivery");
            return;
        }
        try {
            NotificationSender sender = senders.get(delivery.getChannel());
            if (sender == null) {
                throw new IllegalStateException("No sender for channel " + delivery.getChannel());
            }
            sender.send(delivery);
            delivery.setStatus(DeliveryStatus.SENT);
            delivery.setSentAt(Instant.now());
            delivery.setLastError(null);
            log.debug("Notification delivery {} sent", delivery.getId());
        } catch (Exception e) {
            delivery.setLastError(e.getClass().getSimpleName());
            if (delivery.getAttempts() >= properties.getMaxAttempts()) {
                delivery.setStatus(DeliveryStatus.FAILED);
                log.error("Notification delivery {} failed after {} attempts", delivery.getId(), delivery.getAttempts());
            } else {
                delivery.setNextAttemptAt(Instant.now().plus(retryDelay(delivery.getAttempts())));
                log.warn("Notification delivery {} failed, will retry", delivery.getId());
            }
        }
    }

    private Duration retryDelay(int attempts) {
        return properties.getRetryDelay().multipliedBy(1L << Math.min(attempts - 1, 10));
    }

}
