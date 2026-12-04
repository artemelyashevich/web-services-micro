package com.elyashevich.user_ms.controller;

import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpConfirmationResponse;
import com.elyashevich.utills.otp.OtpService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth/otp")
@RequiredArgsConstructor
public class OtpController {
    private final OtpService otpService;

    @PostMapping("/confirm")
    public OtpConfirmationResponse confirm(@RequestBody @Valid CheckOtpRequest request) {
        return otpService.confirm(request);
    }
}
