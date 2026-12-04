package com.elyashevich.communication_ms.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.communication.OtpCommand;
import com.elyashevich.utills.communication.OtpReply;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpService;
import com.elyashevich.utills.otp.OtpType;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

class OtpCommandListenerTest {
    private final OtpService service = mock(OtpService.class);
    private final OtpCommandListener listener = new OtpCommandListener(service);

    @Test
    void expiredCommandDoesNotConsumeOtp() {
        OtpCommand command = new OtpCommand(OtpCommand.Operation.CONSUME, null, null,
            OtpType.EMAIL_VERIFICATION, null, "opaque", System.currentTimeMillis() - 1);
        assertEquals(AppExceptionCode.EX503, call(command).error());
        verifyNoInteractions(service);
    }

    @Test
    void remoteValidationFailurePreservesCodeWithoutDetails() {
        CheckOtpRequest request = new CheckOtpRequest("request", "123456");
        when(service.verify(request, OtpType.LOGIN)).thenThrow(new AppException("sensitive", AppExceptionCode.EX429));
        OtpReply reply = call(new OtpCommand(OtpCommand.Operation.VERIFY, null, null, OtpType.LOGIN,
            request, null, System.currentTimeMillis() + 10000));
        assertEquals(AppExceptionCode.EX429, reply.error());
        assertFalse(JsonHelper.mapper.writeValueAsString(reply).contains("sensitive"));
    }

    @Test
    void redeliveredMutationIsNotRepeated() {
        OtpCommand command = new OtpCommand(OtpCommand.Operation.CONSUME, null, null,
            OtpType.EMAIL_VERIFICATION, null, "opaque", System.currentTimeMillis() + 10000);
        MessageProperties properties = new MessageProperties();
        properties.setRedelivered(true);
        Message reply = listener.handle(new Message(JsonHelper.mapper.writeValueAsBytes(command), properties));
        assertEquals(AppExceptionCode.EX503, JsonHelper.mapper.readValue(reply.getBody(), OtpReply.class).error());
        verifyNoInteractions(service);
    }

    private OtpReply call(OtpCommand command) {
        Message reply = listener.handle(new Message(JsonHelper.mapper.writeValueAsBytes(command), new MessageProperties()));
        return JsonHelper.mapper.readValue(reply.getBody(), OtpReply.class);
    }
}
