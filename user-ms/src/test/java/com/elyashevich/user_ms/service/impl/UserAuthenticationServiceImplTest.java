package com.elyashevich.user_ms.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.user.User;
import com.elyashevich.user_ms.dto.auth.RefreshTokenRequest;
import com.elyashevich.user_ms.dto.auth.RegisterPreparationRequest;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.repository.RefreshTokenRepository;
import com.elyashevich.user_ms.repository.UserRepository;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtType;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpService;
import com.elyashevich.utills.otp.OtpType;
import com.elyashevich.utills.session.UserSessionService;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class UserAuthenticationServiceImplTest {
    private final JwtService jwt = mock(JwtService.class);
    private final OtpService otp = mock(OtpService.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final UserSessionService sessions = mock(UserSessionService.class);
    private final UserAuthenticationServiceImpl service = new UserAuthenticationServiceImpl(jwt, otp, passwords, refreshTokens, users, sessions);
    private final UUID id = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        when(passwords.encode(anyString())).thenReturn("dummy");
        service.initializeDummyPassword();
        user = User.builder().id(id).email("user@example.com").passwordHash("hash").verified(true).build();
    }

    @Test
    void unknownEmailPerformsDummyPasswordCheckAndDoesNotSendOtp() {
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.login(new UserLoginRequest(user.getEmail(), "password")));
        verify(passwords).matches("password", "dummy");
        verifyNoInteractions(otp, jwt);
    }

    @Test
    void unverifiedAccountCannotLogInEvenWithMatchingPassword() {
        user.setVerified(false);
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwords.matches("password", "hash")).thenReturn(true);
        assertThrows(AppException.class, () -> service.login(new UserLoginRequest(user.getEmail(), "password")));
        verifyNoInteractions(otp, jwt);
    }

    @Test
    void validCredentialsSendOtpWithoutIssuingTokens() {
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwords.matches("password", "hash")).thenReturn(true);
        service.login(new UserLoginRequest(user.getEmail(), "password"));
        verify(otp).prepare(id, user.getEmail(), OtpType.LOGIN);
        verifyNoInteractions(jwt);
    }

    @Test
    void verifiedAccountCannotRegisterAgain() {
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(users.findLockedById(id)).thenReturn(Optional.of(user));
        assertThrows(AppException.class, () -> service.registration(new RegisterPreparationRequest(user.getEmail())));
        verifyNoInteractions(otp);
    }

    @Test
    void revokedRefreshTokenCannotIssueTokens() {
        when(jwt.extractUserId("old", JwtType.REFRESH)).thenReturn(id);
        when(users.findLockedById(id)).thenReturn(Optional.of(user));
        when(refreshTokens.findByUserIdAndTokenHash(eq(id), anyString())).thenReturn(Optional.empty());
        assertThrows(AppException.class, () -> service.refresh(new RefreshTokenRequest("old")));
        verify(jwt, never()).generateToken(any(), any());
    }

    @Test
    void passwordByteLimitRejectsUnicodeBeforePasswordEncoder() {
        assertThrows(AppException.class, () -> service.login(new UserLoginRequest(user.getEmail(), "я".repeat(37))));
        verify(passwords, never()).matches(anyString(), anyString());
        verifyNoInteractions(users, otp, jwt);
    }

    @Test
    void expiredStoredRefreshCannotIssueTokens() {
        when(jwt.extractUserId("old", JwtType.REFRESH)).thenReturn(id);
        when(users.findLockedById(id)).thenReturn(Optional.of(user));
        when(refreshTokens.findByUserIdAndTokenHash(eq(id), anyString())).thenReturn(Optional.of(
            com.elyashevich.dto.user.RefreshToken.builder().expiresAt(Instant.now().minusSeconds(1)).build()));
        assertThrows(AppException.class, () -> service.refresh(new RefreshTokenRequest("old")));
        verify(jwt, never()).generateToken(any(), any());
    }

    @Test
    void confirmedLoginStoresOnlyHashAndCreatesSessionAfterCommit() {
        var request = new CheckOtpRequest("request", "123456");
        when(otp.verify(request, OtpType.LOGIN)).thenReturn(id);
        when(users.findLockedById(id)).thenReturn(Optional.of(user));
        when(jwt.generateToken(any(), eq(JwtType.ACCESS))).thenReturn("access");
        when(jwt.generateToken(any(), eq(JwtType.REFRESH))).thenReturn("refresh");
        when(jwt.extractExpiration("refresh", JwtType.REFRESH)).thenReturn(Date.from(Instant.now().plusSeconds(3600)));
        TransactionSynchronizationManager.initSynchronization();
        try {
            var response = service.confirmLogin(request);
            assertEquals("refresh", response.refreshToken());
            verify(refreshTokens).deleteByUserId(id);
            verify(refreshTokens).save(argThat(token -> token.getTokenHash().length() == 64 && !token.getTokenHash().equals("refresh")));
            verifyNoInteractions(sessions);
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCommit());
            verify(sessions).createSession("access", user);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
