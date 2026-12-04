package com.elyashevich.utills.auth;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.UserSession;
import com.elyashevich.utills.configuration.AuthProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceImplTest {

    private static final String SECRET = "test-only-key-with-at-least-thirty-two-bytes";
    private final JwtService service = new JwtServiceImpl(new AuthProperties(SECRET, SECRET, 3600));

    @Test
    void extractsTheSignedRoleForEverySupportedRole() {
        for (Role role : Role.values()) {
            var session = UserSession.builder().id(UUID.randomUUID()).role(role).build();
            String token = service.generateToken(session, JwtType.ACCESS);
            assertEquals(role, service.extractRole(token));
        }
    }

    @Test
    void rejectsMissingUnknownAndUnsignedRoles() {
        for (Object role : new Object[] {null, "SUPERUSER", 42}) {
            var builder = Jwts.builder().setSubject(UUID.randomUUID().toString())
                .setExpiration(new Date(System.currentTimeMillis() + 60000));
            if (role != null) builder.claim("role", role);
            String token = builder.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)),
                SignatureAlgorithm.HS256).compact();
            assertThrows(AppException.class, () -> service.extractRole(token));
        }
        String unsigned = Jwts.builder().setSubject(UUID.randomUUID().toString()).claim("role", "LANDLORD").compact();
        assertThrows(AppException.class, () -> service.extractRole(unsigned));
    }

    @Test
    void successiveRefreshTokensAreUnique() {
        UserSession session = UserSession.builder().id(UUID.randomUUID()).build();
        assertNotEquals(service.generateToken(session, JwtType.REFRESH),
            service.generateToken(session, JwtType.REFRESH));
    }

    @Test
    void malformedSubjectIsUnauthorized() {
        String token = Jwts.builder().setSubject("invalid-uuid")
            .setExpiration(new Date(System.currentTimeMillis() + 60000))
            .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
            .compact();
        assertThrows(AppException.class, () -> service.extractUserId(token));
    }
}
