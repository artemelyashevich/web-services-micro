package com.elyashevich.dto.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AppExceptionCode {

    EX500("TECHNICAL_ERROR", 500),
    EX503("SERVICE_UNAVAILABLE", 503),
    EX404("NO_SUCH_ENTITY", 404),
    EX400("VALIDATION_FAILED", 400),
    EX403("ACCESS_DENIED", 403),
    EX409("DATA_INTEGRITY_VIOLATION", 409),
    EX400_MALFORMED("MALFORMED_REQUEST", 400),
    EX404_ROUTE("ROUTE_NOT_FOUND", 404),
    EX401("UNAUTHORIZED", 401),
    EX429("RATE_LIMITED", 429),
    EX429_IP_BLOCKED("IP_BLOCKED", 429),
    EX403_USER_BLOCKED("USER_BLOCKED", 403);

    private final String label;
    private final int code;
}
