package com.elyashevich.utills.auth;

import com.elyashevich.dto.user.UserSession;
import java.util.Date;
import java.util.UUID;

public interface JwtService {

    String generateToken(UserSession userProfile, JwtType tokenType);

    void validateToken(String token, JwtType tokenType);

    Date extractExpiration(String token);

    UUID extractUserId(String token);

    Date extractExpiration(String token, JwtType jwtType);

    UUID extractUserId(String token, JwtType tokenType);
}
