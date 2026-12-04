package com.elyashevich.user_ms.controller;

import com.elyashevich.dto.exception.AppException;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(AppException.class)
    public ResponseEntity<Map<String, String>> handle(AppException exception) {
        var code = exception.getAppExceptionCode();
        return ResponseEntity.status(code.getCode()).body(Map.of("code", code.getLabel()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> conflict() {
        return ResponseEntity.status(409).body(Map.of("code", "DATA_INTEGRITY_VIOLATION"));
    }
}
