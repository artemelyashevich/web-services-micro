package com.elyashevich.dto.user;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serializable;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class UserSession implements Serializable {

    private UUID id;
    @JsonIgnore
    private String sessionFingerprint;
    private String email;
    @Builder.Default
    private Role role = Role.LANDLORD;

    public static UserSession of(User user) {
        return UserSession.builder()
            .id(user.getId())
            .email(user.getEmail())
            .role(user.getRole())
            .build();
    }
}