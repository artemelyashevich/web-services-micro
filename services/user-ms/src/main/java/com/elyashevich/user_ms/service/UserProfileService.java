package com.elyashevich.user_ms.service;

import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserProfile;
import com.elyashevich.user_ms.dto.profile.ProfileRequest;
import com.elyashevich.user_ms.dto.profile.ProfileResponse;
import com.elyashevich.user_ms.repository.UserProfileRepository;
import com.elyashevich.user_ms.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserProfileService {

    private final UserRepository users;
    private final UserProfileRepository profiles;

    @Transactional(readOnly = true)
    public ProfileResponse get(UUID id) {
        User user = findUser(id);
        UserProfile profile = profiles.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found"));
        return ProfileResponse.from(user, profile);
    }

    @Transactional
    public ProfileResponse replace(UUID id, ProfileRequest request) {
        User user = findUser(id);
        UserProfile profile = profiles.findById(id)
            .orElseGet(() -> UserProfile.builder().user(user).userId(id).build());
        profile.setFirstName(request.firstName().strip());
        profile.setLastName(request.lastName().strip());
        profile.setPhone(request.phone());
        profile.setAvatarUrl(request.avatarUrl());
        profile.setBio(request.bio());
        UserProfile saved = profiles.save(profile);
        log.info("Updated profile for user {}", id);
        return ProfileResponse.from(user, saved);
    }

    private User findUser(UUID id) {
        return users.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
