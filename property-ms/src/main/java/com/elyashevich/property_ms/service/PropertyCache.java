package com.elyashevich.property_ms.service;

import com.elyashevich.property_ms.dto.PropertyView;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
class PropertyCache {

    private static final Duration TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    Optional<PropertyView> read(UUID id, long version) {
        try {
            String value = redis.opsForValue().get(key(id, version));
            return value == null ? Optional.empty() : Optional.ofNullable(json.readValue(value, PropertyView.class));
        } catch (DataAccessException | JacksonException exception) {
            log.debug("Property cache read failed: {}", exception.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    void write(PropertyView view, long version) {
        try {
            redis.opsForValue().set(key(view.id(), version), json.writeValueAsString(view), TTL);
        } catch (DataAccessException | JacksonException exception) {
            log.debug("Property cache write failed: {}", exception.getClass().getSimpleName());
        }
    }

    private String key(UUID id, long version) {
        return "property-ms:property:v1:" + id + ":" + version;
    }
}
