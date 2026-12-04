package com.elyashevich.user_ms.service;

import com.elyashevich.user_ms.dto.auth.CompleteRegistrationRequest;
import com.elyashevich.user_ms.dto.auth.RefreshTokenRequest;
import com.elyashevich.user_ms.dto.auth.RegisterPreparationRequest;
import com.elyashevich.user_ms.dto.auth.UserAuthResponse;
import com.elyashevich.user_ms.dto.auth.UserLoginRequest;
import com.elyashevich.utills.otp.CheckOtpRequest;
import com.elyashevich.utills.otp.OtpResponse;

/** Email verification and two-factor login; credentials alone never issue tokens. */
public interface UserAuthenticationService {
    OtpResponse registration(RegisterPreparationRequest request);
    UserAuthResponse completeRegistration(CompleteRegistrationRequest request);
    OtpResponse login(UserLoginRequest request);
    UserAuthResponse confirmLogin(CheckOtpRequest request);
    UserAuthResponse refresh(RefreshTokenRequest request);
    void logout();
}
