package com.feedback.feedback.config;

import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.modules.feedback.model.dto.FeedbackResponseDto;
import com.feedback.feedback.modules.privilege.controller.dto.PrivilegeResponseDto;
import com.feedback.feedback.modules.privilege.controller.dto.RolePrivilegeResponseDto;
import com.feedback.feedback.modules.role.model.dto.RoleResponseDto;
import com.feedback.feedback.modules.user.model.dto.UserCacheDto;
import com.feedback.feedback.modules.user.model.dto.UserResponseDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.data.redis.autoconfigure.JedisClientConfigurationBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import redis.clients.jedis.JedisPoolConfig;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configuration
@EnableCaching
public class RedisConfig implements CachingConfigurer {

    @Value("${app.cache.key-prefix:feedback:local:v1:}")
    private String cacheKeyPrefix;

    @Value("${spring.data.redis.jedis.pool.max-active:8}")
    private int poolMaxActive;

    @Value("${spring.data.redis.jedis.pool.max-idle:4}")
    private int poolMaxIdle;

    @Value("${spring.data.redis.jedis.pool.min-idle:0}")
    private int poolMinIdle;

    @Value("${spring.data.redis.jedis.pool.max-wait:1s}")
    private Duration poolMaxWait;

    @Value("${spring.data.redis.jedis.pool.time-between-eviction-runs:60s}")
    private Duration poolTimeBetweenEvictionRuns;

    @Bean
    public JedisClientConfigurationBuilderCustomizer jedisPoolCustomizer() {
        return builder -> {
            JedisPoolConfig poolConfig = new JedisPoolConfig();
            poolConfig.setMaxTotal(poolMaxActive);
            poolConfig.setMaxIdle(poolMaxIdle);
            poolConfig.setMinIdle(poolMinIdle);
            poolConfig.setMaxWait(poolMaxWait);
            // Optimizado para Upstash Redis: evita conexiones zombi cerradas por el servidor
            // sin duplicar comandos PING en cada request (testOnBorrow = false)
            poolConfig.setTestOnBorrow(false);
            poolConfig.setTestOnReturn(false);
            poolConfig.setTestWhileIdle(true);
            poolConfig.setMinEvictableIdleDuration(Duration.ofSeconds(30));
            poolConfig.setTimeBetweenEvictionRuns(poolTimeBetweenEvictionRuns);
            poolConfig.setNumTestsPerEvictionRun(3);
            builder.usePooling().poolConfig(poolConfig);
        };
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        JsonMapper jsonMapper = createCacheJsonMapper();
        RedisCacheConfiguration defaultConfig = createDefaultCacheConfiguration(cacheKeyPrefix);
        Map<String, RedisCacheConfiguration> cacheConfigurations = buildCacheConfigurations(jsonMapper, cacheKeyPrefix);

        RedisCacheWriter cacheWriter = RedisCacheWriter.nonLockingRedisCacheWriter(
                connectionFactory,
                BatchStrategies.scan(500)
        );

        return RedisCacheManager.builder(cacheWriter)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigurations)
                .transactionAware()
                .enableStatistics()
                .build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new RedisCacheErrorHandler();
    }

    public static JsonMapper createCacheJsonMapper() {
        return JsonMapper.builder().build();
    }

    public static RedisCacheConfiguration createDefaultCacheConfiguration(String keyPrefix) {
        BasicPolymorphicTypeValidator ptv = BasicPolymorphicTypeValidator.builder()
                .allowIfSubType("com.feedback.feedback.")
                .allowIfSubType("java.util.")
                .allowIfSubType("java.time.")
                .build();

        GenericJacksonJsonRedisSerializer fallbackSerializer = GenericJacksonJsonRedisSerializer.builder()
                .enableDefaultTyping(ptv)
                .build();

        return baseCacheConfiguration(keyPrefix, Duration.ofMinutes(15))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(fallbackSerializer));
    }

    public static Map<String, RedisCacheConfiguration> buildCacheConfigurations(JsonMapper jsonMapper, String keyPrefix) {
        Map<String, RedisCacheConfiguration> configs = new HashMap<>();

        // Seguridad y autenticación (TTL 15 min)
        configs.put(CacheNames.USER_DETAILS, typedConfig(jsonMapper, keyPrefix, UserCacheDto.class, Duration.ofMinutes(15)));

        // Usuarios y owners (TTL 10-15 min)
        configs.put(CacheNames.OWNERS, listConfig(jsonMapper, keyPrefix, UserResponseDto.class, Duration.ofMinutes(15)));
        configs.put(CacheNames.USER_BY_ID, typedConfig(jsonMapper, keyPrefix, UserResponseDto.class, Duration.ofMinutes(10)));
        configs.put(CacheNames.USERS_ACTIVE, listConfig(jsonMapper, keyPrefix, UserResponseDto.class, Duration.ofMinutes(10)));

        // Feedbacks (TTL 5 min)
        configs.put(CacheNames.FEEDBACKS_BY_RECIPIENT, listConfig(jsonMapper, keyPrefix, FeedbackResponseDto.class, Duration.ofMinutes(5)));
        configs.put(CacheNames.FEEDBACK_BY_ID, typedConfig(jsonMapper, keyPrefix, FeedbackResponseDto.class, Duration.ofMinutes(5)));

        // Catálogos de roles y privilegios (TTL 60 min)
        configs.put(CacheNames.ROLES_ALL, listConfig(jsonMapper, keyPrefix, RoleResponseDto.class, Duration.ofMinutes(60)));
        configs.put(CacheNames.ROLE_BY_ID, typedConfig(jsonMapper, keyPrefix, RoleResponseDto.class, Duration.ofMinutes(60)));
        configs.put(CacheNames.PRIVILEGES_ALL, listConfig(jsonMapper, keyPrefix, PrivilegeResponseDto.class, Duration.ofMinutes(60)));
        configs.put(CacheNames.PRIVILEGE_BY_ID, typedConfig(jsonMapper, keyPrefix, PrivilegeResponseDto.class, Duration.ofMinutes(60)));
        configs.put(CacheNames.ROLES_PRIVILEGES, listConfig(jsonMapper, keyPrefix, RolePrivilegeResponseDto.class, Duration.ofMinutes(60)));

        return configs;
    }

    private static <T> RedisCacheConfiguration typedConfig(
            JsonMapper jsonMapper, String keyPrefix, Class<T> targetClass, Duration ttl) {
        JacksonJsonRedisSerializer<T> serializer = new JacksonJsonRedisSerializer<>(jsonMapper, targetClass);
        return baseCacheConfiguration(keyPrefix, ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(serializer));
    }

    private static <T> RedisCacheConfiguration listConfig(
            JsonMapper jsonMapper, String keyPrefix, Class<T> elementClass, Duration ttl) {
        JavaType listType = jsonMapper.getTypeFactory().constructCollectionType(List.class, elementClass);
        JacksonJsonRedisSerializer<List<T>> serializer = new JacksonJsonRedisSerializer<>(jsonMapper, listType);
        return baseCacheConfiguration(keyPrefix, ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(serializer));
    }

    private static RedisCacheConfiguration baseCacheConfiguration(String keyPrefix, Duration ttl) {
        String normalizedPrefix = keyPrefix.endsWith(":") ? keyPrefix : keyPrefix + ":";
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .computePrefixWith(cacheName -> normalizedPrefix + cacheName + "::")
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()));
    }
}
