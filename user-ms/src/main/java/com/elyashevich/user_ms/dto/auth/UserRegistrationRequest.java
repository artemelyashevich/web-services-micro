package com.elyashevich.user_ms.dto.auth;

public record UserRegistrationRequest(
    String email,
    String password,
    String firstName,
    String lastName,
    String phone,
    String avatarUrl
) {

}
