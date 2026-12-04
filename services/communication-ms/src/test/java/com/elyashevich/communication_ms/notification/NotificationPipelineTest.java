package com.elyashevich.communication_ms.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.communication_ms.configuration.ApplicationProperties;
import com.elyashevich.communication_ms.messaging.NotificationListener;
import com.elyashevich.communication_ms.model.NotificationDelivery;
import com.elyashevich.communication_ms.notification.channel.EmailNotificationChannelStrategy;
import com.elyashevich.communication_ms.notification.dispatch.NotificationDispatcher;
import com.elyashevich.communication_ms.notification.sender.EmailNotificationSender;
import com.elyashevich.communication_ms.notification.template.NotificationTemplateRegistry;
import com.elyashevich.communication_ms.notification.template.NotificationTemplateRenderer;
import com.elyashevich.communication_ms.repository.NotificationDeliveryRepository;
import com.elyashevich.rabbit_utills.consumer.IdempotencyStore;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.communication.Notification;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class NotificationPipelineTest {

    private final NotificationDeliveryRepository repository = mock(NotificationDeliveryRepository.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final IdempotencyStore store = mock(IdempotencyStore.class);
    private final ApplicationProperties properties = new ApplicationProperties();
    private NotificationService service;
    private NotificationDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(repository.save(any())).thenAnswer(invocation -> {
            NotificationDelivery delivery = invocation.getArgument(0);
            delivery.setId(1L);
            return delivery;
        });
        NotificationTemplateRenderer renderer = new NotificationTemplateRenderer(new StaticMessageSource(), properties);
        service = new NotificationServiceImpl(new NotificationTemplateRegistry(properties), repository, renderer,
            List.of(new EmailNotificationChannelStrategy(renderer, repository)), transactions);
        dispatcher = new NotificationDispatcher(repository, properties, transactions,
            List.of(new EmailNotificationSender(mail, properties)), Runnable::run);
        when(mail.createMimeMessage()).thenAnswer(invocation -> new JavaMailSenderImpl().createMimeMessage());
        when(store.claim(any(), any(), any())).thenReturn(IdempotencyStore.Claim.ACQUIRED);
        when(store.complete(any(), any(), any())).thenReturn(true);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void rabbitCommandIsRenderedPersistedAndDispatched(String event, String locale, String subject) throws Exception {
        Notification notification = new Notification(UUID.randomUUID(), "user@example.test", null, null,
            System.currentTimeMillis() + 60000, event, Map.of("code", "123456", "ttlMinutes", 1), locale, UUID.randomUUID());
        NotificationListener listener = new NotificationListener(service, store, 60);
        listener.handle(new Message(JsonHelper.mapper.writeValueAsBytes(notification), new MessageProperties()));

        ArgumentCaptor<NotificationDelivery> saved = ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(repository).save(saved.capture());
        NotificationDelivery delivery = saved.getValue();
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(delivery.getSubject()).isEqualTo(subject);
        assertThat(delivery.getBody()).contains("<html", "lang=\"" + locale + "\"");
        assertThat(delivery.getExpiresAt().toEpochMilli()).isEqualTo(notification.expiresAtEpochMillis());
        verifyNoInteractions(mail);

        when(repository.lockDueDeliveries(anyInt())).thenReturn(List.of(delivery));
        dispatcher.dispatch();

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail).send(sent.capture());
        sent.getValue().saveChanges();
        assertThat(sent.getValue().getSubject()).isEqualTo(subject);
        assertThat(sent.getValue().getAllRecipients()[0].toString()).isEqualTo(notification.recipient());
        String html = html(sent.getValue());
        assertThat(html).contains("<html");
        if (!event.equals("WELCOME")) {
            assertThat(html).contains("123456");
        } else {
            assertThat(html).contains(notification.recipient());
        }
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.SENT);
        verify(repository).updateResult(eq(1L), eq(DeliveryStatus.SENT), any(), eq(null), any(), eq(1));
    }

    @Test
    void repeatedEventDoesNotCreateAnotherDelivery() {
        NotificationDto dto = dto();
        when(repository.existsByEventIdAndChannel(dto.getId(), NotificationChannel.EMAIL)).thenReturn(true);
        service.send(dto);
        verify(repository, never()).save(any());
        verifyNoInteractions(mail);
    }

    @Test
    void concurrentDuplicateIsAcknowledgedAfterOtherTransactionCommitted() {
        NotificationDto dto = dto();
        when(repository.existsByEventIdAndChannel(dto.getId(), NotificationChannel.EMAIL)).thenReturn(false, true);
        doThrow(new DataIntegrityViolationException("Duplicate event")).when(repository).save(any());
        service.send(dto);
    }

    @Test
    void unrelatedDatabaseFailureIsPropagated() {
        doThrow(new DataIntegrityViolationException("Database failure")).when(repository).save(any());
        assertThrows(DataIntegrityViolationException.class, () -> service.send(dto()));
    }

    @Test
    void expiredCommandDoesNotCreateDelivery() {
        NotificationDto dto = dto();
        dto.setExpiresAt(Instant.now().minusSeconds(1));
        service.send(dto);
        verifyNoInteractions(repository, mail);
    }

    @Test
    void expiryDuringDatabaseWaitPreventsSmtpDelivery() {
        NotificationDelivery delivery = pending();
        delivery.setExpiresAt(Instant.now().minusSeconds(1));
        when(repository.lockDueDeliveries(anyInt())).thenReturn(List.of(delivery));
        dispatcher.dispatch();
        verifyNoInteractions(mail);
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(delivery.getLastError()).isEqualTo("Notification expired before delivery");
    }

    @Test
    void smtpFailureSchedulesRetryAndDoesNotPersistSensitiveErrorText() {
        NotificationDelivery delivery = pending();
        when(repository.lockDueDeliveries(anyInt())).thenReturn(List.of(delivery));
        doThrow(new MailSendException("sensitive message content")).when(mail).send(any(MimeMessage.class));
        Instant before = Instant.now();
        dispatcher.dispatch();
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(delivery.getAttempts()).isEqualTo(1);
        assertThat(delivery.getNextAttemptAt()).isAfterOrEqualTo(before.plusSeconds(30));
        assertThat(delivery.getLastError()).doesNotContain("sensitive message content");
        verify(repository).updateResult(eq(1L), eq(DeliveryStatus.PENDING), any(), any(), eq(null), eq(1));
    }

    @Test
    void smtpFailureAtAttemptLimitMarksDeliveryFailed() {
        NotificationDelivery delivery = pending();
        delivery.setAttempts(properties.getNotification().getMaxAttempts() - 1);
        when(repository.lockDueDeliveries(anyInt())).thenReturn(List.of(delivery));
        doThrow(new MailSendException("SMTP unavailable")).when(mail).send(any(MimeMessage.class));
        dispatcher.dispatch();
        assertThat(delivery.getStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(delivery.getAttempts()).isEqualTo(properties.getNotification().getMaxAttempts());
    }

    @Test
    void dispatcherContinuesUntilAllDueBatchesAreProcessed() {
        properties.getNotification().setBatchSize(1);
        when(repository.lockDueDeliveries(1)).thenReturn(List.of(pending()), List.of());
        dispatcher.dispatch();
        verify(repository, org.mockito.Mockito.times(2)).lockDueDeliveries(1);
        verify(mail).send(any(MimeMessage.class));
    }

    @Test
    void legacyTextMailIsEscapedBeforeHtmlDelivery() {
        NotificationDto dto = dto();
        dto.setEventType(null);
        dto.setSubject("Subject");
        dto.setBody("<script>unsafe</script>\nSecond line");
        service.send(dto);
        ArgumentCaptor<NotificationDelivery> saved = ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getBody()).isEqualTo("&lt;script&gt;unsafe&lt;/script&gt;<br>Second line");
    }

    @Test
    void templateFailureIsRecordedWithoutSending() {
        NotificationDto dto = dto();
        dto.setParams(Map.of("user", Map.of()));
        service.send(dto);
        ArgumentCaptor<NotificationDelivery> saved = ArgumentCaptor.forClass(NotificationDelivery.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(DeliveryStatus.FAILED);
        verifyNoInteractions(mail);
    }

    private static Stream<Arguments> templates() {
        return Stream.of(
            Arguments.of("LOGIN_CODE", "ru", "Код для входа"),
            Arguments.of("LOGIN_CODE", "be", "Код для ўваходу"),
            Arguments.of("EMAIL_VERIFICATION", "ru", "Подтверждение email"),
            Arguments.of("EMAIL_VERIFICATION", "be", "Пацверджанне email"),
            Arguments.of("WELCOME", "ru", "Добро пожаловать!"),
            Arguments.of("WELCOME", "be", "Сардэчна запрашаем!"));
    }

    private static NotificationDto dto() {
        return NotificationDto.builder().eventType(NotificationEventType.LOGIN_CODE)
            .receiver("user@example.test").params(Map.of("code", "123456", "ttlMinutes", 1))
            .expiresAt(Instant.now().plusSeconds(60)).build();
    }

    private static NotificationDelivery pending() {
        return NotificationDelivery.builder().id(1L).channel(NotificationChannel.EMAIL)
            .recipient("user@example.test").subject("Subject").body("<p>Body</p>")
            .expiresAt(Instant.now().plusSeconds(60)).build();
    }

    private static String html(Part part) throws Exception {
        if (part.isMimeType("text/html")) {
            return (String) part.getContent();
        }
        if (part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                String result = html(multipart.getBodyPart(i));
                if (!result.isEmpty()) {
                    return result;
                }
            }
        }
        return "";
    }
}
