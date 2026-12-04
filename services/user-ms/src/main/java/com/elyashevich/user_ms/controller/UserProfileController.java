package com.elyashevich.user_ms.controller;

import com.elyashevich.user_ms.dto.profile.ProfileRequest;
import com.elyashevich.user_ms.dto.profile.ProfileResponse;
import com.elyashevich.user_ms.service.UserProfileService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class UserProfileController {

    private final UserProfileService profiles;

    @GetMapping
    public ProfileResponse get(@AuthenticationPrincipal UUID userId) {
        return profiles.get(userId);
    }

    @PutMapping
    public ProfileResponse replace(@AuthenticationPrincipal UUID userId, @Valid @RequestBody ProfileRequest request) {
        return profiles.replace(userId, request);
    }
}
