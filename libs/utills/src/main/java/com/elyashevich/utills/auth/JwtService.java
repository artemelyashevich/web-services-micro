package com.elyashevich.utills.auth;

import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.UserSession;
import java.util.Date;
import java.util.UUID;

public interface JwtService {

    String generateToken(UserSession userProfile, JwtType tokenType);

    void validateToken(String token, JwtType tokenType);

    Date extractExpiration(String token);

    UUID extractUserId(String token);

    /** Extracts the role from a signature-verified access token; missing or unknown roles are unauthorized. */
    Role extractRole(String token);

    Date extractExpiration(String token, JwtType jwtType);

    UUID extractUserId(String token, JwtType tokenType);
}
