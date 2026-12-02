package com.elyashevich.dto.cache;

import com.elyashevich.dto.user.Role;
import com.elyashevich.dto.user.UserSession;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import tools.jackson.core.type.TypeReference;

@Getter
@RequiredArgsConstructor
public enum CacheType {

    OTP_DAILY_FAILURES(new TypeReference<Long>() {
    }),
    USER_SESSION(new TypeReference<UserSession>() {
    }),
    USER_ACTIVE_TOKEN(new TypeReference<String>() {
    }),
    ROLE(new TypeReference<Role>() {
    });

    private final TypeReference<?> type;
}
