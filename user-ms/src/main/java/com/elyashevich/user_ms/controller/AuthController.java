package com.elyashevich.user_ms.controller;

import com.elyashevich.user_ms.dto.auth.CompleteRegistrationRequest;
import com.elyashevich.user_ms.dto.auth.RefreshTokenRequest;
import com.elyashevich.user_ms.dto.auth.RegisterPreparationRequest;
import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.user_ms.service.UserAuthenticationService;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserAuthenticationService authenticationService;

    @PostMapping("/registration")
    public OtpResponse register(@RequestBody @Valid RegisterPreparationRequest request) {
        return authenticationService.registration(request);
    }

    @PostMapping("/registration/complete")
    public UserAuthResponse completeRegistration(@RequestBody @Valid CompleteRegistrationRequest request) {
        return authenticationService.completeRegistration(request);
    }

    @PostMapping("/login")
    public OtpResponse login(@RequestBody @Valid UserLoginRequest request) {
        return authenticationService.login(request);
    }

    @PostMapping("/login/confirm")
    public UserAuthResponse confirmLogin(@RequestBody @Valid CheckOtpRequest request) {
        return authenticationService.confirmLogin(request);
    }

    @PostMapping("/refresh")
    public UserAuthResponse refresh(@RequestBody @Valid RefreshTokenRequest request) {
        return authenticationService.refresh(request);
    }
}
