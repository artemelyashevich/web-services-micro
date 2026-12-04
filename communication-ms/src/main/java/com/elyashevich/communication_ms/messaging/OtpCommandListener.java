package com.elyashevich.communication_ms.messaging;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.communication.CommunicationTopology;
import com.elyashevich.utills.communication.OtpCommand;
import com.elyashevich.utills.communication.OtpReply;
import com.elyashevich.utills.otp.OtpService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OtpCommandListener {
    private final OtpService otpService;

    @RabbitListener(queues = CommunicationTopology.OTP_QUEUE)
    public Message handle(Message message) {
        OtpReply reply;
        try {
            if (Boolean.TRUE.equals(message.getMessageProperties().isRedelivered())) {
                throw new AppException(AppExceptionCode.EX503);
            }
            OtpCommand command = JsonHelper.mapper.readValue(message.getBody(), OtpCommand.class);
            validate(command);
            reply = switch (command.operation()) {
                case PREPARE -> new OtpReply(null, otpService.prepare(command.userId(), command.email(), command.type()), null, null);
                case VERIFY -> new OtpReply(null, null, otpService.verify(command.request(), command.type()), null);
                case CONFIRM -> new OtpReply(null, null, null, otpService.confirm(command.request()));
                case CONSUME -> new OtpReply(null, null, otpService.consumeConfirmation(command.confirmationToken(), command.type()), null);
            };
        } catch (AppException exception) {
            reply = new OtpReply(exception.getAppExceptionCode(), null, null, null);
        } catch (IllegalArgumentException exception) {
            reply = new OtpReply(AppExceptionCode.EX400, null, null, null);
        } catch (RuntimeException exception) {
            reply = new OtpReply(AppExceptionCode.EX503, null, null, null);
        }
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        return new Message(JsonHelper.mapper.writeValueAsBytes(reply), properties);
    }

    private static void validate(OtpCommand command) {
        if (command == null || command.operation() == null) {
            throw new AppException(AppExceptionCode.EX400);
        }
        if (command.deadlineEpochMillis() <= System.currentTimeMillis()) {
            throw new AppException(AppExceptionCode.EX503);
        }
        switch (command.operation()) {
            case PREPARE -> {
                if (command.userId() == null || command.email() == null || command.email().isBlank() || command.type() == null) {
                    throw new AppException(AppExceptionCode.EX400);
                }
            }
            case VERIFY, CONFIRM -> {
                if (command.request() == null || command.request().requestId() == null
                    || command.request().requestId().isBlank() || command.request().code() == null
                    || !command.request().code().matches("[0-9]{6}")
                    || command.operation() == OtpCommand.Operation.VERIFY && command.type() == null) {
                    throw new AppException(AppExceptionCode.EX400);
                }
            }
            case CONSUME -> {
                if (command.confirmationToken() == null || command.confirmationToken().isBlank() || command.type() == null) {
                    throw new AppException(AppExceptionCode.EX400);
                }
            }
        }
    }
}
