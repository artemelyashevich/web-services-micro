package com.elyashevich.user_ms.repository;

import com.elyashevich.dto.user.RefreshToken;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    Optional<RefreshToken> findByUserIdAndTokenHash(UUID userId, String tokenHash);
    void deleteByUserId(UUID userId);
}
