package com.elyashevich.utills.configuration;

import com.elyashevich.utills.lock.LockService;
import com.elyashevich.utills.lock.aspect.DistributedLockAspect;
import com.elyashevich.utills.lock.impl.RedissonLockServiceImpl;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnClass(RedissonClient.class)
@ConditionalOnProperty("app.lock.enabled")
public class LockAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RedissonClient redissonClient(
        @Value("${spring.data.redis.host:localhost}") String redisHost,
        @Value("${spring.data.redis.port:6379}") int redisPort
    ) {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://" + redisHost + ":" + redisPort);
        return Redisson.create(config);
    }

    @Bean
    @ConditionalOnMissingBean
    public LockService lockService(RedissonClient redissonClient) {
        return new RedissonLockServiceImpl(redissonClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public DistributedLockAspect distributedLockAspect(LockService lockService) {
        return new DistributedLockAspect(lockService);
    }
}
