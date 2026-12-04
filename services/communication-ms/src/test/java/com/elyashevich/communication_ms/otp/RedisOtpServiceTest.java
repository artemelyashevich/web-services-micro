package com.elyashevich.communication_ms.otp;

import com.elyashevich.utills.communication.Notification;
import com.elyashevich.utills.communication.NotificationPublisher;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpResponse;
import com.elyashevich.utills.otp.OtpType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

class RedisOtpServiceTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class, org.mockito.Mockito.withSettings().mockMaker("mock-maker-subclass"));
    private final NotificationPublisher mail = mock(NotificationPublisher.class, org.mockito.Mockito.withSettings().mockMaker("mock-maker-subclass"));
    private final OtpProperties properties = new OtpProperties();
    private final RedisOtpService service = new RedisOtpService(redis, mail, properties);
    private final UUID userId = UUID.randomUUID();

    @Test
    void preparationSendsSixDigitCodeAndReturnsOnlyChallengeMetadata() {
        java.util.concurrent.atomic.AtomicLong scriptTime = new java.util.concurrent.atomic.AtomicLong();
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenAnswer(invocation -> {
            scriptTime.set(System.currentTimeMillis());
            return 1L;
        });
        OtpResponse response = service.prepare(userId, "user@example.test", OtpType.LOGIN);
        ArgumentCaptor<Notification> message = ArgumentCaptor.forClass(Notification.class);
        verify(mail).publish(message.capture());
        assertEquals("user@example.test", message.getValue().recipient());
        assertEquals("LOGIN_CODE", message.getValue().eventType());
        assertTrue(((String) message.getValue().params().get("code")).matches("[0-9]{6}"));
        assertEquals(5L, message.getValue().params().get("ttlMinutes"));
        assertTrue(message.getValue().expiresAtEpochMillis() <= scriptTime.get() + properties.getTtl().toMillis());
        assertEquals(300, response.expiresInSeconds());
        assertEquals(60, response.resendAfterSeconds());
        UUID.fromString(response.requestId());
    }

    @Test
    void cooldownRejectsResend() {
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class))).thenReturn(-2L);
        AppException exception = assertThrows(AppException.class,
            () -> service.prepare(userId, "user@example.test", OtpType.LOGIN));
        assertEquals(AppExceptionCode.EX429, exception.getAppExceptionCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void consumedChallengeCannotBeReused() {
        HashOperations<String, Object, Object> hashes = mock(HashOperations.class, org.mockito.Mockito.withSettings().mockMaker("mock-maker-subclass"));
        when(redis.opsForHash()).thenReturn(hashes);
        when(hashes.get(anyString(), eq("user"))).thenReturn(userId.toString());
        when(hashes.get(anyString(), eq("type"))).thenReturn("LOGIN");
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
            .thenReturn(userId.toString(), "EXPIRED");
        CheckOtpRequest request = new CheckOtpRequest("challenge", "123456");
        assertEquals(userId, service.verify(request, OtpType.LOGIN));
        assertEquals(AppExceptionCode.EX401,
            assertThrows(AppException.class, () -> service.verify(request, OtpType.LOGIN)).getAppExceptionCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void confirmationIsConsumedOnceAndBoundToPurpose() {
        ValueOperations<String, String> values = mock(ValueOperations.class, org.mockito.Mockito.withSettings().mockMaker("mock-maker-subclass"));
        when(redis.opsForValue()).thenReturn(values);
        when(values.getAndDelete(anyString())).thenReturn("EMAIL_VERIFICATION:" + userId, null);
        assertEquals(userId, service.consumeConfirmation("opaque-token", OtpType.EMAIL_VERIFICATION));
        assertEquals(AppExceptionCode.EX401,
            assertThrows(AppException.class, () -> service.consumeConfirmation("opaque-token", OtpType.EMAIL_VERIFICATION))
                .getAppExceptionCode());
        when(values.getAndDelete(anyString())).thenReturn("EMAIL_VERIFICATION:" + userId);
        assertThrows(AppException.class, () -> service.consumeConfirmation("other-token", OtpType.LOGIN));
    }
}
