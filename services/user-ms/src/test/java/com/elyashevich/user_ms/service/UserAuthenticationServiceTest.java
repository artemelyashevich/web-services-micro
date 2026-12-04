package com.elyashevich.user_ms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserProfile;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.dto.auth.UserRegistrationRequest;
import com.elyashevich.user_ms.repository.UserProfileRepository;
import com.elyashevich.user_ms.service.impl.UserAuthenticationServiceImpl;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtType;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class UserAuthenticationServiceTest {

    private static final String PASSWORD = "correct-password";
    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    private UserService users;

    @Mock
    private UserProfileRepository profiles;

    @Mock
    private JwtService jwt;

    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(4);
    private UserAuthenticationService authentication;

    @BeforeEach
    void setUp() {
        authentication = new UserAuthenticationServiceImpl(users, profiles, jwt, passwords);
    }

    @Test
    void registrationStoresHashedCredentialsAndProfile() {
        when(users.save(any())).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(USER_ID);
            return user;
        });
        when(jwt.generateToken(any(), eq(JwtType.ACCESS))).thenReturn("access-token");

        assertEquals("access-token", authentication.registration(registration(Role.LANDLORD)).accessToken());

        ArgumentCaptor<User> account = ArgumentCaptor.forClass(User.class);
        verify(users).save(account.capture());
        assertEquals("owner@example.com", account.getValue().getEmail());
        assertEquals(Role.LANDLORD, account.getValue().getRole());
        assertNotEquals(PASSWORD, account.getValue().getPasswordHash());
        assertTrue(passwords.matches(PASSWORD, account.getValue().getPasswordHash()));

        ArgumentCaptor<UserProfile> profile = ArgumentCaptor.forClass(UserProfile.class);
        verify(profiles).save(profile.capture());
        assertEquals(USER_ID, profile.getValue().getUserId());
        assertEquals("Alice", profile.getValue().getFirstName());
    }

    @Test
    void registrationRejectsAdminRole() {
        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
            () -> authentication.registration(registration(Role.ADMIN)));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        verifyNoInteractions(users, profiles, jwt);
    }

    @Test
    void loginIssuesAccessTokenOnlyForMatchingCredentials() {
        User user = User.builder().id(USER_ID).passwordHash(passwords.encode(PASSWORD)).build();
        when(users.findByEmail("owner@example.com")).thenReturn(Optional.of(user));
        when(jwt.generateToken(any(), eq(JwtType.ACCESS))).thenReturn("access-token");

        assertEquals("access-token",
            authentication.login(new UserLoginRequest("OWNER@example.com", PASSWORD)).accessToken());
        ResponseStatusException failure = assertThrows(ResponseStatusException.class,
            () -> authentication.login(new UserLoginRequest("owner@example.com", "wrong-password")));
        assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
    }

    private UserRegistrationRequest registration(Role role) {
        return new UserRegistrationRequest("OWNER@example.com", PASSWORD, " Alice ", "Doe", null, null, role);
    }
}
