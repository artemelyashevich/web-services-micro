package com.elyashevich.user_ms.dto.auth;

public record UserAuthResponse(
    String accessToken,
    String refreshToken
) {

}
