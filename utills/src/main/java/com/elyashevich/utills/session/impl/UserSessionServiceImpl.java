package com.elyashevich.utills.session.impl;

import com.elyashevich.dto.cache.CacheType;
import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserSession;
import com.elyashevich.utills.auth.HeaderUtil;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtType;
import com.elyashevich.utills.cache.CacheService;
import com.elyashevich.utills.security.AuthenticatedUser;
import com.elyashevich.utills.session.SessionFingerprint;
import com.elyashevich.utills.session.UserSessionService;
import com.elyashevich.utills.transaction.TransactionUtil;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@RequiredArgsConstructor
public class UserSessionServiceImpl implements UserSessionService {

    private static final long MINIMUM_TTL_SECONDS = 60;

    private final JwtService jwtService;
    @Autowired
    private HttpServletRequest httpServletRequest;
    private final CacheService cacheService;

    @Override
    public UserSession getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser authenticatedUser) {
            return authenticatedUser.getSession();
        }
        String token = HeaderUtil.getToken(httpServletRequest);
        UUID userId = jwtService.extractUserId(token, JwtType.ACCESS);
        return findActiveSession(userId, token)
            .orElseThrow(() -> new AppException(AppExceptionCode.EX401));
    }

    @Override
    public Optional<UserSession> findCurrentUserSafety() {
        if (httpServletRequest.getHeader(HttpHeaders.AUTHORIZATION) == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(getCurrentUser());
        } catch (Exception e) {
            log.debug("Current user session is not available: {}", e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public Optional<UserSession> findActiveSession(UUID userId, String token) {
        List<Optional<?>> entries = cacheService.getAll(userId.toString(), CacheType.USER_ACTIVE_TOKEN, CacheType.USER_SESSION);
        boolean active = entries.get(0)
            .map(activeToken -> MessageDigest.isEqual(
                ((String) activeToken).getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8)))
            .orElse(false);
        return active ? entries.get(1).map(UserSession.class::cast).map(session ->
            session.toBuilder().sessionFingerprint(SessionFingerprint.of(token)).build()) : Optional.empty();
    }

    @Override
    public boolean isSessionActive(UUID userId, String fingerprint) {
        return cacheService.<String>get(CacheType.USER_ACTIVE_TOKEN, userId.toString())
            .map(SessionFingerprint::of).filter(fingerprint::equals).isPresent();
    }

    @Override
    public void createSession(String token, User user) {
        UUID userId = jwtService.extractUserId(token, JwtType.ACCESS);
        cacheService.replaceUserSession(userId.toString(), token, UserSession.of(user), resolveTtl(token))
            .filter(previous -> !previous.equals(token))
            .ifPresent(previous -> publishRevocation(userId, previous));
    }

    @Override
    public void invalidateSession(String userId) {
        cacheService.deleteUserSession(userId).ifPresent(token -> publishRevocation(UUID.fromString(userId), token));
    }

    @Override
    public boolean invalidateSession(UUID userId, String fingerprint) {
        String key = userId.toString();
        Optional<String> removed = cacheService.<String>get(CacheType.USER_ACTIVE_TOKEN, key)
            .filter(token -> SessionFingerprint.of(token).equals(fingerprint))
            .flatMap(token -> cacheService.deleteUserSession(key, token));
        removed.ifPresent(token -> publishRevocation(userId, token));
        return removed.isPresent();
    }

    private void publishRevocation(UUID userId, String token) {
        // TODO: use RABBIT_MQ
        //applicationEventPublisher.publishEvent(new UserSessionInvalidatedEvent(userId, SessionFingerprint.of(token)));
    }

    @Override
    public void refreshSession(User user) {
        UserSession session = UserSession.of(user);
        String userId = session.getId().toString();
        cacheService.<String>get(CacheType.USER_ACTIVE_TOKEN, userId).ifPresent(token -> {
            Runnable refresh = () -> {
                if (cacheService.refreshUserSession(userId, token, session)) {
                    // TODO: use RABBIT_MQ
                    //applicationEventPublisher.publishEvent(new UserSessionRefreshedEvent(session.getId()));
                }
            };
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionUtil.afterCommit(refresh);
            } else {
                refresh.run();
            }
        });
    }

    private Duration resolveTtl(String token) {
        Instant expiration = jwtService.extractExpiration(token, JwtType.ACCESS).toInstant();
        Instant now = Instant.now();
        Duration ttl = Duration.between(now, expiration);
        if (ttl.isNegative()) {
            log.warn("Token has already expired! Expiration: {}, now: {}", expiration, now);
            throw new AppException(AppExceptionCode.EX401);
        }
        if (ttl.getSeconds() < MINIMUM_TTL_SECONDS) {
            log.warn("Token lifetime is too short: {}s. Setting minimum TTL: {}s", ttl.getSeconds(), MINIMUM_TTL_SECONDS);
            return Duration.ofSeconds(MINIMUM_TTL_SECONDS);
        }
        return ttl;
    }
}
