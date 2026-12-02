package com.elyashevich.user_ms.service.impl;

import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.dto.auth.UserRegistrationRequest;
import com.elyashevich.user_ms.service.UserAuthenticationService;
import com.elyashevich.user_ms.service.UserService;
import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.session.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserAuthenticationServiceImpl implements UserAuthenticationService {

    private final UserService userService;
    private final UserSessionService userSessionService;
    private final JwtService jwtService;

    @Override
    public UserAuthResponse registration(UserRegistrationRequest registrationRequest) {
        return null;
    }

    @Override
    public UserAuthResponse login(UserLoginRequest loginRequest) {
        return null;
    }

    @Override
    public void logout() {

    }
}
