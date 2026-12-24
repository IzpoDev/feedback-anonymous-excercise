package com.feedback.feedback.config;

import com.feedback.feedback.common.cache.CacheEvictionService;
import com.feedback.feedback.common.cache.CacheNames;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import redis.clients.jedis.exceptions.JedisConnectionException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

class RedisCacheErrorHandlerTest {

    @Test
    void errorHandlerAbsorbsJedisConnectionErrorsGracefully() {
        RedisCacheErrorHandler handler = new RedisCacheErrorHandler();
        Cache cache = mock(Cache.class);
        when(cache.getName()).thenReturn(CacheNames.USER_DETAILS);
        JedisConnectionException ex = new JedisConnectionException("Unexpected end of stream");

        assertDoesNotThrow(() -> handler.handleCacheGetError(ex, cache, "alice"));
        assertDoesNotThrow(() -> handler.handleCachePutError(ex, cache, "alice", "payload"));
        assertDoesNotThrow(() -> handler.handleCacheEvictError(ex, cache, "alice"));
        assertDoesNotThrow(() -> handler.handleCacheClearError(ex, cache));
    }

    @Test
    void cacheEvictionServiceDoesNotPropagateRedisFailures() {
        CacheManager cacheManager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(cacheManager.getCache(anyString())).thenReturn(cache);
        doThrow(new JedisConnectionException("Connection timed out")).when(cache).evict(any());
        doThrow(new JedisConnectionException("Connection timed out")).when(cache).clear();

        CacheEvictionService evictionService = new CacheEvictionService(cacheManager);

        assertDoesNotThrow(() -> evictionService.evictUserCaches(1L, "old", "new"));
        assertDoesNotThrow(evictionService::evictAllUserDetails);
    }
}
