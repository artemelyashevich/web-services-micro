package com.elyashevich.utills.communication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpType;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class RabbitOtpServiceTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final RabbitOtpService service = new RabbitOtpService(rabbit,
        new CommunicationProperties(Duration.ofSeconds(5), Duration.ofSeconds(5)));

    @Test
    void timeoutFailsClosedWithoutRetryingConsumption() {
        AppException error = assertThrows(AppException.class,
            () -> service.consumeConfirmation("opaque-token", OtpType.EMAIL_VERIFICATION));
        assertEquals(AppExceptionCode.EX503, error.getAppExceptionCode());
        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).sendAndReceive(eq(CommunicationTopology.EXCHANGE), eq(CommunicationTopology.OTP_ROUTING_KEY), message.capture());
        OtpCommand command = JsonHelper.mapper.readValue(message.getValue().getBody(), OtpCommand.class);
        assertEquals(OtpCommand.Operation.CONSUME, command.operation());
        assertEquals("5000", message.getValue().getMessageProperties().getExpiration());
    }

    @Test
    void remoteRateLimitIsPreserved() {
        when(rabbit.sendAndReceive(any(String.class), any(String.class), any(Message.class)))
            .thenReturn(new Message(JsonHelper.mapper.writeValueAsBytes(new OtpReply(AppExceptionCode.EX429, null, null, null)),
                new MessageProperties()));
        AppException error = assertThrows(AppException.class,
            () -> service.verify(new CheckOtpRequest("challenge", "123456"), OtpType.LOGIN));
        assertEquals(AppExceptionCode.EX429, error.getAppExceptionCode());
    }

    @Test
    void malformedReplyFailsClosed() {
        when(rabbit.sendAndReceive(any(String.class), any(String.class), any(Message.class)))
            .thenReturn(new Message("not-json".getBytes(java.nio.charset.StandardCharsets.UTF_8), new MessageProperties()));
        assertEquals(AppExceptionCode.EX503, assertThrows(AppException.class,
            () -> service.confirm(new CheckOtpRequest("challenge", "123456"))).getAppExceptionCode());
    }
}
