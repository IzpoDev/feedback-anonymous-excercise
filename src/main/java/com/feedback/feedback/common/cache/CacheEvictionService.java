package com.feedback.feedback.common.cache;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class CacheEvictionService {

    private final CacheManager cacheManager;

    public void evictUserDetails(String username) {
        if (username != null && !username.isBlank()) {
            evictKey(CacheNames.USER_DETAILS, username);
        }
    }

    public void evictAllUserDetails() {
        clearCache(CacheNames.USER_DETAILS);
    }

    public void evictUserCaches(Long userId, String oldUsername, String newUsername) {
        if (userId != null) {
            evictKey(CacheNames.USER_BY_ID, userId);
        }
        evictUserDetails(oldUsername);
        if (newUsername != null && !newUsername.equals(oldUsername)) {
            evictUserDetails(newUsername);
        }
        evictKey(CacheNames.USERS_ACTIVE, CacheNames.ALL_KEY);
        evictKey(CacheNames.OWNERS, CacheNames.ALL_KEY);
    }

    public void evictUserProfileCaches(Long userId) {
        if (userId != null) {
            evictKey(CacheNames.USER_BY_ID, userId);
        }
        evictKey(CacheNames.USERS_ACTIVE, CacheNames.ALL_KEY);
        evictKey(CacheNames.OWNERS, CacheNames.ALL_KEY);
    }

    public void evictFeedbackCaches(Long feedbackId, Long recipientId) {
        if (feedbackId != null) {
            evictKey(CacheNames.FEEDBACK_BY_ID, feedbackId);
        }
        if (recipientId != null) {
            evictKey(CacheNames.FEEDBACKS_BY_RECIPIENT, recipientId);
        }
    }

    public void evictRoleCaches(Long roleId) {
        if (roleId != null) {
            evictKey(CacheNames.ROLE_BY_ID, roleId);
        }
        evictKey(CacheNames.ROLES_ALL, CacheNames.ALL_KEY);
        evictKey(CacheNames.ROLES_PRIVILEGES, CacheNames.ALL_KEY);
        evictAllUserDetails();
    }

    public void evictPrivilegeCaches(Long privilegeId) {
        if (privilegeId != null) {
            evictKey(CacheNames.PRIVILEGE_BY_ID, privilegeId);
        }
        evictKey(CacheNames.PRIVILEGES_ALL, CacheNames.ALL_KEY);
        evictKey(CacheNames.ROLES_PRIVILEGES, CacheNames.ALL_KEY);
        evictAllUserDetails();
    }

    private void evictKey(String cacheName, Object key) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.evict(key);
            }
        } catch (RuntimeException ex) {
            log.warn("No se pudo invalidar la clave '{}' en la caché '{}': {}", key, cacheName, ex.getMessage());
        }
    }

    private void clearCache(String cacheName) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.clear();
            }
        } catch (RuntimeException ex) {
            log.warn("No se pudo limpiar la caché '{}': {}", cacheName, ex.getMessage());
        }
    }
}
