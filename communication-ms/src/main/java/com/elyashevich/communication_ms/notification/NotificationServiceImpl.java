package com.elyashevich.communication_ms.notification;

import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.model.UserLocale;
import com.elyashevich.communication_ms.notification.channel.NotificationChannelStrategy;
import com.elyashevich.communication_ms.notification.template.NotificationTemplateRegistry;
import com.elyashevich.communication_ms.notification.template.NotificationTemplateRenderer;
import com.elyashevich.communication_ms.repository.NotificationDeliveryRepository;
import com.elyashevich.dto.user.User;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;

@Slf4j
@Service
public class NotificationServiceImpl implements NotificationService {

    private final NotificationTemplateRegistry templateRegistry;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationTemplateRenderer renderer;
    private final Map<NotificationChannel, NotificationChannelStrategy> strategies;
    private final TransactionTemplate readTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    public NotificationServiceImpl(NotificationTemplateRegistry templateRegistry,
                                   NotificationDeliveryRepository deliveryRepository,
                                   NotificationTemplateRenderer renderer,
                                   List<NotificationChannelStrategy> strategies,
                                   PlatformTransactionManager transactionManager) {
        this.templateRegistry = templateRegistry;
        this.deliveryRepository = deliveryRepository;
        this.renderer = renderer;
        this.strategies = strategies.stream()
            .collect(Collectors.toMap(NotificationChannelStrategy::getChannel, Function.identity()));
        this.readTransactionTemplate = new TransactionTemplate(transactionManager);
        this.readTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(transactionManager);
    }


    @Override
    public void send(@NonNull NotificationDto dto) {
        if (dto.getId() == null || dto.getReceiver() == null || dto.getReceiver().isBlank()
            || dto.getReceiver().length() > 320 || dto.getReceiver().contains("\r") || dto.getReceiver().contains("\n")) {
            throw new IllegalArgumentException("A notification ID and recipient are required");
        }
        if (dto.getExpiresAt() != null && !dto.getExpiresAt().isAfter(Instant.now())) {
            return;
        }
        DeliveryPlan plan = readTransactionTemplate.execute(status -> plan(dto, new SingleLookups()));
        if (plan == null || plan.deliveries().isEmpty()) {
            return;
        }
        renderAll(dto, plan);
        try {
            writeTransactionTemplate.executeWithoutResult(status -> save(plan));
        } catch (DataIntegrityViolationException exception) {
            // A concurrent delivery of the same event may have committed after the planning read.
            if (!plan.deliveries().stream().allMatch(planned ->
                deliveryRepository.existsByEventIdAndChannel(dto.getId(), planned.delivery().getChannel()))) {
                throw exception;
            }
        }
    }

    private void renderAll(NotificationDto dto, DeliveryPlan plan) {
        Map<String, Object> variables = templateVariables(dto, plan.user(), plan.locale());
        plan.deliveries().forEach(planned -> render(dto, planned, variables, plan.locale()));
    }

    private void save(DeliveryPlan plan) {
        plan.deliveries().forEach(planned -> planned.strategy().save(planned.delivery()));
    }

    private DeliveryPlan plan(NotificationDto dto, DeliveryLookups lookups) {
        NotificationEventType eventType = dto.getEventType();
        User user = null;
        UserLocale locale = UserLocale.fromCode(dto.getLocale());
        List<PlannedDelivery> deliveries = new ArrayList<>();

        Set<NotificationChannel> channels = (eventType == null ? Set.of(NotificationChannel.EMAIL)
            : templateRegistry.findChannels(eventType)).stream()
            .filter(channel -> dto.getChannels() == null || dto.getChannels().contains(channel))
            .collect(Collectors.toSet());
        if (channels.isEmpty()) {
            throw new IllegalArgumentException("No notification channels or templates for event " + eventType);
        }

        channels.forEach(channel -> {
            NotificationChannelStrategy strategy = strategies.get(channel);
            if (strategy == null) {
                log.warn("No strategy for notification channel {}", channel);
                return;
            }
            if (lookups.isQueued(dto.getId(), channel)) {
                log.debug("Notification event {} via {} already queued", dto.getId(), channel);
                return;
            }
            String recipient = strategy.resolveRecipient(dto, user);
            if (recipient == null) {
                log.warn("No recipient for notification {} via {}, user {}", eventType, channel, dto.getUserId());
                return;
            }
            String templateName = eventType == null ? null
                : templateRegistry.findTemplateName(eventType, channel, locale).orElseThrow();
            NotificationDelivery delivery = createDelivery(dto, strategy, recipient);
            deliveries.add(new PlannedDelivery(strategy, delivery, templateName));
        });
        return new DeliveryPlan(user, locale, deliveries);
    }

    private NotificationDelivery createDelivery(NotificationDto dto, NotificationChannelStrategy strategy, String recipient) {
        return NotificationDelivery.builder()
            .event(dto.getEventType())
            .eventId(dto.getId())
            .channel(strategy.getChannel())
            .userId(dto.getUserId())
            .recipient(recipient)
            .expiresAt(dto.getExpiresAt())
            .build();
    }

    private void render(NotificationDto dto, PlannedDelivery planned, Map<String, Object> variables, UserLocale locale) {
        NotificationDelivery delivery = planned.delivery();
        try {
            if (planned.templateName() == null) {
                if (dto.getSubject() == null || dto.getSubject().isBlank() || dto.getSubject().length() > 998
                    || dto.getSubject().contains("\r") || dto.getSubject().contains("\n") || dto.getBody() == null
                    || dto.getBody().length() > 65536) {
                    throw new IllegalArgumentException("A valid subject and body are required");
                }
                delivery.setSubject(dto.getSubject());
                delivery.setBody(HtmlUtils.htmlEscape(dto.getBody()).replace("\n", "<br>"));
                return;
            }
            String subject = renderer.renderFragment(
                planned.templateName(), NotificationTemplateRenderer.SUBJECT_FRAGMENT, variables, locale.toLocale());
            delivery.setSubject(subject);
            delivery.setBody(planned.strategy().renderBody(planned.templateName(), subject, variables, locale.toLocale()));
        } catch (Exception e) {
            log.error("Failed to render template {} for event {}", planned.templateName(), dto.getId());
            delivery.setBody("");
            delivery.setStatus(DeliveryStatus.FAILED);
            delivery.setLastError("Template rendering failed");
        }
    }

    private Map<String, Object> templateVariables(NotificationDto dto, User user, UserLocale locale) {
        Map<String, Object> variables = new HashMap<>(Optional.ofNullable(dto.getParams()).orElse(Map.of()));
        if (user != null) {
            Map<String, Object> userVariables = new HashMap<>();
            userVariables.put("id", user.getId());
            userVariables.put("email", user.getEmail());
            variables.put("user", userVariables);
        }
        variables.putIfAbsent("user", Map.of(
            "displayName", locale == UserLocale.BE ? "карыстальнік" : "пользователь",
            "email", dto.getReceiver()));
        variables.put("locale", locale.getCode());
        return variables;
    }

    private interface DeliveryLookups {

        boolean isQueued(UUID eventId, NotificationChannel channel);
    }

    private class SingleLookups implements DeliveryLookups {

        @Override
        public boolean isQueued(UUID eventId, NotificationChannel channel) {
            return deliveryRepository.existsByEventIdAndChannel(eventId, channel);
        }
    }

    private record DeliveryPlan(User user, UserLocale locale, List<PlannedDelivery> deliveries) {

    }

    private record PlannedDelivery(NotificationChannelStrategy strategy, NotificationDelivery delivery, String templateName) {

    }
}
