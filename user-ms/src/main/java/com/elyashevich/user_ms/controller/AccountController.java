package com.elyashevich.user_ms.controller;

import com.elyashevich.dto.user.UserSession;
import com.elyashevich.user_ms.service.UserAuthenticationService;
import com.elyashevich.utills.session.UserSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account")
@RequiredArgsConstructor
public class AccountController {
    private final UserAuthenticationService authenticationService;
    private final UserSessionService userSessionService;

    @GetMapping("/me")
    public UserSession currentUser() {
        return userSessionService.getCurrentUser();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        authenticationService.logout();
    }
}
