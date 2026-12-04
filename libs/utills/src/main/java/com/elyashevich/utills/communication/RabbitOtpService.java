package com.elyashevich.utills.communication;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.utills.JsonHelper;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpConfirmationResponse;
import com.elyashevich.utills.otp.OtpResponse;
import com.elyashevich.utills.otp.OtpService;
import com.elyashevich.utills.otp.OtpType;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

/** RPC adapter. Mutating operations are deliberately sent once and never retried. */
public class RabbitOtpService implements OtpService {
    private final RabbitTemplate rabbit;
    private final long timeoutMillis;

    public RabbitOtpService(RabbitTemplate rabbit, CommunicationProperties properties) {
        this.rabbit = rabbit;
        this.timeoutMillis = properties.rpcTimeout().toMillis();
        if (timeoutMillis <= 0) {
            throw new IllegalArgumentException("RPC timeout must be positive");
        }
    }

    @Override
    public OtpResponse prepare(UUID userId, String email, OtpType type) {
        OtpResponse result = call(new OtpCommand(OtpCommand.Operation.PREPARE, userId, email, type, null, null, deadline())).prepared();
        if (result == null) throw unavailable();
        return result;
    }

    @Override
    public UUID verify(CheckOtpRequest request, OtpType type) {
        UUID result = call(new OtpCommand(OtpCommand.Operation.VERIFY, null, null, type, request, null, deadline())).userId();
        if (result == null) throw unavailable();
        return result;
    }

    @Override
    public OtpConfirmationResponse confirm(CheckOtpRequest request) {
        OtpConfirmationResponse result = call(new OtpCommand(OtpCommand.Operation.CONFIRM, null, null, null, request, null, deadline())).confirmation();
        if (result == null) throw unavailable();
        return result;
    }

    @Override
    public UUID consumeConfirmation(String token, OtpType type) {
        UUID result = call(new OtpCommand(OtpCommand.Operation.CONSUME, null, null, type, null, token, deadline())).userId();
        if (result == null) throw unavailable();
        return result;
    }

    private long deadline() {
        return System.currentTimeMillis() + timeoutMillis;
    }

    private OtpReply call(OtpCommand command) {
        OtpReply reply;
        try {
            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            properties.setExpiration(Long.toString(timeoutMillis));
            Message response = rabbit.sendAndReceive(CommunicationTopology.EXCHANGE, CommunicationTopology.OTP_ROUTING_KEY,
                new Message(JsonHelper.mapper.writeValueAsBytes(command), properties));
            if (response == null) throw unavailable();
            reply = JsonHelper.mapper.readValue(response.getBody(), OtpReply.class);
        } catch (Exception exception) {
            throw unavailable();
        }
        if (reply == null) throw unavailable();
        if (reply.error() != null) throw new AppException(reply.error());
        return reply;
    }

    private static AppException unavailable() {
        return new AppException(AppExceptionCode.EX503);
    }
}
