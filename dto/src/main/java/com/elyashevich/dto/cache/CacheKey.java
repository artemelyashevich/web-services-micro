package com.elyashevich.dto.cache;

public record CacheKey(

    CacheType type,

    String key
) {

}
