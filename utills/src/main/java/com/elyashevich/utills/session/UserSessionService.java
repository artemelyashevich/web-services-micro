package com.elyashevich.utills.session;

import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserSession;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionService {

    UserSession getCurrentUser();

    Optional<UserSession> findCurrentUserSafety();

    Optional<UserSession> findActiveSession(UUID userId, String token);

    boolean isSessionActive(UUID userId, String fingerprint);

    void createSession(String token, User user);

    void invalidateSession(String userId);

    boolean invalidateSession(UUID userId, String fingerprint);

    void refreshSession(User user);
}