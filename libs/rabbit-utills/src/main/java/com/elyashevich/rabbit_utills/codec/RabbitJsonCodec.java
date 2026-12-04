package com.elyashevich.rabbit_utills.codec;

import tools.jackson.databind.ObjectMapper;

public class RabbitJsonCodec {
    private final ObjectMapper mapper;

    public RabbitJsonCodec(ObjectMapper mapper) {
        this.mapper = java.util.Objects.requireNonNull(mapper);
    }

    public byte[] encode(Object value) {
        return mapper.writeValueAsBytes(value);
    }

    public <T> T decode(byte[] body, Class<T> type) {
        return mapper.readValue(body, type);
    }
}
