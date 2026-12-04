package com.elyashevich.user_ms.dto.profile;

import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.User;
import com.elyashevich.dto.user.UserProfile;
import java.util.UUID;

public record ProfileResponse(
    UUID id,
    String email,
    Role role,
    String firstName,
    String lastName,
    String phone,
    String avatarUrl,
    String bio
) {
    public static ProfileResponse from(User user, UserProfile profile) {
        return new ProfileResponse(user.getId(), user.getEmail(), user.getRole(),
            profile.getFirstName(), profile.getLastName(), profile.getPhone(), profile.getAvatarUrl(), profile.getBio());
    }
}
