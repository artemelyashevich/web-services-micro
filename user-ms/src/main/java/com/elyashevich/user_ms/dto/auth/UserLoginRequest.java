package com.elyashevich.user_ms.dto.auth;

public record UserLoginRequest(
    String email,
    String password
) {

}
