package com.elyashevich.utills.configuration;

import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.auth.JwtServiceImpl;
import com.elyashevich.utills.cache.CacheService;
import com.elyashevich.utills.cache.RedisCacheServiceImpl;
import com.elyashevich.utills.session.UserSessionService;
import com.elyashevich.utills.session.impl.UserSessionServiceImpl;
import io.jsonwebtoken.Jwts;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

@AutoConfiguration
@ConditionalOnClass(Jwts.class)
@EnableConfigurationProperties(AuthProperties.class)
public class JwtAutoConfiguration {

    /** Provides the Redis cache required for user sessions when authentication is configured. */
    @Bean
    @ConditionalOnProperty("app.auth.access-secret")
    @ConditionalOnMissingBean(CacheService.class)
    public CacheService cacheService(StringRedisTemplate redisTemplate) {
        return new RedisCacheServiceImpl(redisTemplate);
    }

    @Bean
    @ConditionalOnProperty("app.auth.access-secret")
    @ConditionalOnMissingBean
    public JwtService jwtService(AuthProperties authProperties) {
        return new JwtServiceImpl(authProperties);
    }

    /** Provides request-bound user sessions only in servlet applications. */
    @Bean
    @ConditionalOnProperty("app.auth.access-secret")
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnMissingBean
    public UserSessionService userSessionService(JwtService jwtService, CacheService cacheService) {
        return new UserSessionServiceImpl(jwtService, cacheService);
    }
}
