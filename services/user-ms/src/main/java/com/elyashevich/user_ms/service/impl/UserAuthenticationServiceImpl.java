package com.elyashevich.user_ms.service.impl;

import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserProfile;
import com.elyashevich.dto.user.UserSession;
import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.dto.auth.UserRegistrationRequest;
import com.elyashevich.user_ms.repository.UserProfileRepository;
import com.elyashevich.user_ms.service.UserAuthenticationService;
import com.elyashevich.user_ms.service.UserService;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtType;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Slf4j
public class UserAuthenticationServiceImpl implements UserAuthenticationService {

    private final UserService userService;
    private final UserProfileRepository profiles;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final String dummyPasswordHash;

    public UserAuthenticationServiceImpl(
        UserService userService, UserProfileRepository profiles, JwtService jwtService, PasswordEncoder passwordEncoder
    ) {
        this.userService = userService;
        this.profiles = profiles;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.dummyPasswordHash = passwordEncoder.encode("unused-password");
    }

    @Override
    @Transactional
    public UserAuthResponse registration(UserRegistrationRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid registration role");
        }
        checkPasswordLength(request.password());
        String email = normalizeEmail(request.email());
        User user;
        try {
            user = userService.save(User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .role(request.role() == null ? Role.TENANT : request.role())
                .build());
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered", exception);
        }
        profiles.save(UserProfile.builder()
            .user(user)
            .userId(user.getId())
            .firstName(request.firstName().strip())
            .lastName(request.lastName().strip())
            .phone(request.phone())
            .avatarUrl(request.avatarUrl())
            .build());
        log.info("Registered user {}", user.getId());
        return accessToken(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserAuthResponse login(UserLoginRequest request) {
        checkPasswordLength(request.password());
        var user = userService.findByEmail(normalizeEmail(request.email()));
        String hash = user.map(User::getPasswordHash).orElse(dummyPasswordHash);
        if (!passwordEncoder.matches(request.password(), hash) || user.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        return accessToken(user.orElseThrow());
    }

    private UserAuthResponse accessToken(User user) {
        return new UserAuthResponse(jwtService.generateToken(UserSession.of(user), JwtType.ACCESS));
    }

    private static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static void checkPasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 UTF-8 bytes");
        }
    }
}
