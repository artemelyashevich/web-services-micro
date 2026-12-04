package com.elyashevich.user_ms.service.impl;

import com.elyashevich.dto.exception.AppException;
import com.elyashevich.dto.exception.AppExceptionCode;
import com.elyashevich.dto.user.RefreshToken;
import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserProfile;
import com.elyashevich.dto.user.UserSession;
import com.elyashevich.user_ms.dto.auth.CompleteRegistrationRequest;
import com.elyashevich.user_ms.dto.auth.RefreshTokenRequest;
import com.elyashevich.user_ms.dto.auth.RegisterPreparationRequest;
import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.repository.RefreshTokenRepository;
import com.elyashevich.user_ms.repository.UserRepository;
import com.elyashevich.user_ms.service.UserAuthenticationService;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtType;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpResponse;
import com.elyashevich.utills.otp.OtpService;
import com.elyashevich.utills.otp.OtpType;
import com.elyashevich.utills.session.UserSessionService;
import com.elyashevich.utills.transaction.TransactionUtil;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserAuthenticationServiceImpl implements UserAuthenticationService {

    private final JwtService jwtService;
    private final OtpService otpService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final UserSessionService userSessionService;
    private String dummyPasswordHash;

    @PostConstruct
    void initializeDummyPassword() {
        dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional
    public OtpResponse registration(RegisterPreparationRequest request) {
        User user = userRepository.findByEmail(request.email()).orElseGet(() -> userRepository.saveAndFlush(
            User.builder().email(request.email()).passwordHash(dummyPasswordHash).build()));
        user = lock(user.getId());
        if (user.isVerified()) {
            throw new AppException(AppExceptionCode.EX409);
        }
        return otpService.prepare(user.getId(), user.getEmail(), OtpType.EMAIL_VERIFICATION);
    }

    @Override
    @Transactional
    public UserAuthResponse completeRegistration(CompleteRegistrationRequest request) {
        ensurePasswordLength(request.password());
        User user = lock(otpService.consumeConfirmation(request.confirmationToken(), OtpType.EMAIL_VERIFICATION));
        if (user.isVerified()) {
            throw new AppException(AppExceptionCode.EX409);
        }
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setVerified(true);
        user.setProfile(UserProfile.builder().user(user).firstName(request.firstName()).lastName(request.lastName())
            .phone(request.phone()).avatarUrl(request.avatarUrl()).build());
        return issueTokens(user);
    }

    @Override
    @Transactional
    public OtpResponse login(UserLoginRequest request) {
        ensurePasswordLength(request.password());
        User user = userRepository.findByEmail(request.email()).orElse(null);
        boolean matches = passwordEncoder.matches(request.password(), user == null ? dummyPasswordHash : user.getPasswordHash());
        if (!matches || user == null || !user.isVerified()) {
            throw new AppException(AppExceptionCode.EX401);
        }
        return otpService.prepare(user.getId(), user.getEmail(), OtpType.LOGIN);
    }

    @Override
    @Transactional
    public UserAuthResponse confirmLogin(CheckOtpRequest request) {
        User user = lock(otpService.verify(request, OtpType.LOGIN));
        ensureVerified(user);
        return issueTokens(user);
    }

    @Override
    @Transactional
    public UserAuthResponse refresh(RefreshTokenRequest request) {
        UUID userId = jwtService.extractUserId(request.refreshToken(), JwtType.REFRESH);
        User user = lock(userId);
        RefreshToken stored = refreshTokenRepository.findByUserIdAndTokenHash(userId, hash(request.refreshToken()))
            .orElseThrow(() -> new AppException(AppExceptionCode.EX401));
        if (!stored.getExpiresAt().isAfter(Instant.now())) {
            throw new AppException(AppExceptionCode.EX401);
        }
        ensureVerified(user);
        return issueTokens(user);
    }

    @Override
    @Transactional
    public void logout() {
        UUID userId = userSessionService.getCurrentUser().getId();
        lock(userId);
        refreshTokenRepository.deleteByUserId(userId);
        TransactionUtil.afterCommit(() -> userSessionService.invalidateSession(userId.toString()));
        SecurityContextHolder.clearContext();
    }

    private User lock(UUID id) {
        return userRepository.findLockedById(id).orElseThrow(() -> new AppException(AppExceptionCode.EX401));
    }

    private static void ensureVerified(User user) {
        if (!user.isVerified()) {
            throw new AppException(AppExceptionCode.EX401);
        }
    }

    private UserAuthResponse issueTokens(User user) {
        UserSession session = UserSession.of(user);
        String access = jwtService.generateToken(session, JwtType.ACCESS);
        String refresh = jwtService.generateToken(session, JwtType.REFRESH);
        refreshTokenRepository.deleteByUserId(user.getId());
        refreshTokenRepository.save(RefreshToken.builder().user(user).tokenHash(hash(refresh))
            .expiresAt(jwtService.extractExpiration(refresh, JwtType.REFRESH).toInstant()).build());
        TransactionUtil.afterCommit(() -> userSessionService.createSession(access, user));
        return new UserAuthResponse(access, refresh);
    }

    private static void ensurePasswordLength(String password) {
        // BCrypt limits input in bytes, while Bean Validation counts UTF-16 characters.
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new AppException(AppExceptionCode.EX400);
        }
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required", exception);
        }
    }
}
