package com.elyashevich.communication_ms.otp;

import com.elyashevich.utills.communication.Notification;
import com.elyashevich.utills.communication.NotificationPublisher;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpConfirmationResponse;
import com.elyashevich.utills.otp.OtpResponse;
import com.elyashevich.utills.otp.OtpService;
import com.elyashevich.utills.otp.OtpType;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/** Redis scripts serialize challenge creation and consumption across service instances. */
@RequiredArgsConstructor
public class RedisOtpService implements OtpService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PREFIX = "real-estate:otp:";
    private static final RedisScript<Long> PREPARE = new DefaultRedisScript<>("""
        local failures = tonumber(redis.call('get', KEYS[4]) or '0')
        if failures >= tonumber(ARGV[7]) then return -1 end
        if redis.call('exists', KEYS[2]) == 1 then return -2 end
        local requests = tonumber(redis.call('get', KEYS[3]) or '0')
        if requests >= tonumber(ARGV[6]) then return -1 end
        requests = redis.call('incr', KEYS[3])
        if requests == 1 then redis.call('pexpire', KEYS[3], ARGV[5]) end
        redis.call('psetex', KEYS[2], ARGV[4], '1')
        local previous = redis.call('get', KEYS[1])
        if previous then redis.call('del', previous) end
        redis.call('psetex', KEYS[1], ARGV[3], KEYS[5])
        redis.call('hset', KEYS[5], 'user', ARGV[1], 'type', ARGV[2], 'hash', ARGV[8], 'attempts', '0')
        redis.call('pexpire', KEYS[5], ARGV[3])
        return 1
        """, Long.class);
    private static final RedisScript<String> VERIFY = new DefaultRedisScript<>("""
        if redis.call('exists', KEYS[1]) == 0 then return 'EXPIRED' end
        local user = redis.call('hget', KEYS[1], 'user')
        local kind = redis.call('hget', KEYS[1], 'type')
        local failures = tonumber(redis.call('get', KEYS[2]) or '0')
        if failures >= tonumber(ARGV[4]) then redis.call('del', KEYS[1]); return 'LIMIT' end
        local attempts = redis.call('hincrby', KEYS[1], 'attempts', 1)
        if attempts > tonumber(ARGV[3]) then redis.call('del', KEYS[1]); return 'LIMIT' end
        if kind == ARGV[1] and redis.call('hget', KEYS[1], 'hash') == ARGV[2] then
            redis.call('del', KEYS[1])
            if redis.call('get', KEYS[3]) == KEYS[1] then redis.call('del', KEYS[3]) end
            return user
        end
        failures = redis.call('incr', KEYS[2])
        if failures == 1 then redis.call('pexpire', KEYS[2], ARGV[5]) end
        if attempts >= tonumber(ARGV[3]) or failures >= tonumber(ARGV[4]) then
            redis.call('del', KEYS[1]); return 'LIMIT'
        end
        return 'INVALID'
        """, String.class);

    private final StringRedisTemplate redis;
    private final NotificationPublisher notificationPublisher;
    private final OtpProperties properties;

    @Override
    public OtpResponse prepare(UUID userId, String email, OtpType type) {
        long expiresAt = System.currentTimeMillis() + properties.getTtl().toMillis();
        String requestId = UUID.randomUUID().toString();
        String code = String.format(java.util.Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        String userKey = userKey(userId, type);
        Long result = redis.execute(PREPARE,
            List.of(userKey + ":active", userKey + ":cooldown", userKey + ":requests", userKey + ":failures", requestKey(requestId)),
            userId.toString(), type.name(), millis(properties.getTtl()), millis(properties.getResendCooldown()),
            millis(properties.getDailyWindow()), Integer.toString(properties.getDailyRequestLimit()),
            Integer.toString(properties.getDailyFailureLimit()), hash(code));
        if (result == null) {
            throw new AppException(AppExceptionCode.EX503);
        }
        if (result < 0) {
            throw new AppException(result == -2 ? "OTP resend cooldown is active" : "OTP daily limit exceeded", AppExceptionCode.EX429);
        }
        try {
            notificationPublisher.publish(new Notification(UUID.randomUUID(), email,
                null, null, expiresAt,
                type == OtpType.LOGIN ? "LOGIN_CODE" : "EMAIL_VERIFICATION",
                java.util.Map.of("code", code, "ttlMinutes", properties.getTtl().toMinutes()), "ru", userId));
        } catch (RuntimeException exception) {
            redis.delete(requestKey(requestId));
            throw new AppException("OTP delivery failed", AppExceptionCode.EX503);
        }
        return new OtpResponse(requestId, properties.getTtl().toSeconds(), properties.getResendCooldown().toSeconds());
    }

    @Override
    public UUID verify(CheckOtpRequest request, OtpType type) {
        if (request == null || request.requestId() == null || request.code() == null) {
            throw new AppException(AppExceptionCode.EX400);
        }
        String key = requestKey(request.requestId());
        Object user = redis.opsForHash().get(key, "user");
        Object storedType = redis.opsForHash().get(key, "type");
        if (user == null || storedType == null) {
            throw new AppException("OTP expired or already used", AppExceptionCode.EX401);
        }
        String userKey = userKey(UUID.fromString(user.toString()), OtpType.valueOf(storedType.toString()));
        String result = redis.execute(VERIFY, List.of(key, userKey + ":failures", userKey + ":active"),
            type.name(), hash(request.code()), Integer.toString(properties.getMaxAttempts()),
            Integer.toString(properties.getDailyFailureLimit()), millis(properties.getDailyWindow()));
        if (result == null) {
            throw new AppException(AppExceptionCode.EX503);
        }
        if ("LIMIT".equals(result)) {
            throw new AppException("OTP attempt limit exceeded", AppExceptionCode.EX429);
        }
        if ("INVALID".equals(result) || "EXPIRED".equals(result)) {
            throw new AppException("Invalid or expired OTP", AppExceptionCode.EX401);
        }
        return UUID.fromString(result);
    }

    @Override
    public OtpConfirmationResponse confirm(CheckOtpRequest request) {
        if (request == null || request.requestId() == null) {
            throw new AppException(AppExceptionCode.EX400);
        }
        Object type = redis.opsForHash().get(requestKey(request.requestId()), "type");
        if (type != null && !OtpType.EMAIL_VERIFICATION.name().equals(type.toString())) {
            throw new AppException("OTP type cannot be confirmed separately", AppExceptionCode.EX400);
        }
        UUID userId = verify(request, OtpType.EMAIL_VERIFICATION);
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        redis.opsForValue().set(confirmationKey(token), OtpType.EMAIL_VERIFICATION.name() + ":" + userId,
            properties.getConfirmationTtl());
        return new OtpConfirmationResponse(token, OtpType.EMAIL_VERIFICATION, properties.getConfirmationTtl().toSeconds());
    }

    @Override
    public UUID consumeConfirmation(String token, OtpType type) {
        if (token == null || token.isBlank()) {
            throw new AppException(AppExceptionCode.EX401);
        }
        String confirmation = redis.opsForValue().getAndDelete(confirmationKey(token));
        if (confirmation == null || !confirmation.startsWith(type.name() + ":")) {
            throw new AppException("Invalid or expired OTP confirmation", AppExceptionCode.EX401);
        }
        return UUID.fromString(confirmation.substring(confirmation.indexOf(':') + 1));
    }

    private static String userKey(UUID userId, OtpType type) {
        return PREFIX + "user:" + userId + ":" + type;
    }

    private static String requestKey(String requestId) {
        return PREFIX + "request:" + requestId;
    }

    private static String confirmationKey(String token) {
        return PREFIX + "confirmation:" + hash(token);
    }

    private static String millis(java.time.Duration duration) {
        if (duration == null || duration.isNegative() || duration.isZero()) {
            throw new IllegalStateException("OTP durations must be positive");
        }
        return Long.toString(duration.toMillis());
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
