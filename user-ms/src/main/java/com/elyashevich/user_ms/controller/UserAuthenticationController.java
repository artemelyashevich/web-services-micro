package com.elyashevich.user_ms.controller;

import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.dto.auth.UserRegistrationRequest;
import com.elyashevich.user_ms.service.UserAuthenticationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class UserAuthenticationController {

    private final UserAuthenticationService authentication;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserAuthResponse register(@Valid @RequestBody UserRegistrationRequest request) {
        return authentication.registration(request);
    }

    @PostMapping("/login")
    public UserAuthResponse login(@Valid @RequestBody UserLoginRequest request) {
        return authentication.login(request);
    }
}
