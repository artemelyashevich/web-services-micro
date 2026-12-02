package com.elyashevich.user_ms.service;

import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.dto.auth.UserRegistrationRequest;

public interface UserAuthenticationService {
    UserAuthResponse registration(UserRegistrationRequest registrationRequest);

    UserAuthResponse login(UserLoginRequest loginRequest);

    void logout();
}
