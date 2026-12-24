package com.feedback.feedback.config;

import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.modules.feedback.model.dto.FeedbackResponseDto;
import com.feedback.feedback.modules.privilege.controller.dto.PrivilegeResponseDto;
import com.feedback.feedback.modules.privilege.controller.dto.RolePrivilegeResponseDto;
import com.feedback.feedback.modules.role.model.dto.RoleResponseDto;
import com.feedback.feedback.modules.user.model.dto.UserCacheDto;
import com.feedback.feedback.modules.user.model.dto.UserResponseDto;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import tools.jackson.databind.json.JsonMapper;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RedisConfigSerializationTest {

    private static final String PREFIX = "feedback:test:v1:";

    @Test
    void jedisIsOnClasspathAndLettuceIsExcluded() {
        assertDoesNotThrow(() -> Class.forName("redis.clients.jedis.Jedis"));
        assertDoesNotThrow(() -> Class.forName("org.apache.commons.pool2.impl.GenericObjectPoolConfig"));
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.lettuce.core.RedisClient"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void typedSerializersRoundTripCleanJsonIncludingImmutableListsAndLocalDateTime() {
        JsonMapper mapper = RedisConfig.createCacheJsonMapper();
        Map<String, RedisCacheConfiguration> configs = RedisConfig.buildCacheConfigurations(mapper, PREFIX);

        // 1. UserCacheDto (con active y authorities)
        RedisCacheConfiguration userDetailsCfg = configs.get(CacheNames.USER_DETAILS);
        assertEquals(Duration.ofMinutes(15), userDetailsCfg.getTtlFunction().getTimeToLive("k", "v"));
        assertEquals(PREFIX + CacheNames.USER_DETAILS + "::", userDetailsCfg.getKeyPrefixFor(CacheNames.USER_DETAILS));

        UserCacheDto userCache = new UserCacheDto("alice", "{bcrypt}hash", true, List.of("ROLE_OWNER", "READ_FEEDBACK"));
        ByteBuffer serializedUser = userDetailsCfg.getValueSerializationPair().write(userCache);
        String userJson = StandardCharsets.UTF_8.decode(serializedUser.duplicate()).toString();
        assertFalse(userJson.contains("@class"), "El JSON tipado no debe incrustar metadatos @class");

        UserCacheDto deserializedUser = (UserCacheDto) userDetailsCfg.getValueSerializationPair().read(serializedUser);
        assertNotNull(deserializedUser);
        assertEquals("alice", deserializedUser.getUsername());
        assertEquals(Boolean.TRUE, deserializedUser.getActive());
        assertEquals(List.of("ROLE_OWNER", "READ_FEEDBACK"), deserializedUser.getAuthorities());

        // 2. List<UserResponseDto> inmutable (Java 21 List.of / .toList())
        RedisCacheConfiguration ownersCfg = configs.get(CacheNames.OWNERS);
        List<UserResponseDto> owners = List.of(
                new UserResponseDto(1L, "https://cdn/pic.png", "owner1", "owner1@mail.com", "OWNER")
        );
        ByteBuffer serializedOwners = ownersCfg.getValueSerializationPair().write(owners);
        List<UserResponseDto> deserializedOwners = (List<UserResponseDto>) ownersCfg.getValueSerializationPair().read(serializedOwners);
        assertNotNull(deserializedOwners);
        assertEquals(1, deserializedOwners.size());
        assertEquals("owner1", deserializedOwners.get(0).getUsername());

        // 3. List<FeedbackResponseDto> con LocalDateTime
        RedisCacheConfiguration feedbacksCfg = configs.get(CacheNames.FEEDBACKS_BY_RECIPIENT);
        assertEquals(Duration.ofMinutes(5), feedbacksCfg.getTtlFunction().getTimeToLive("k", "v"));
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 24, 17, 30, 0);
        List<FeedbackResponseDto> feedbacks = List.of(
                new FeedbackResponseDto(10L, "Excelente trabajo", "owner1", createdAt, true)
        );
        ByteBuffer serializedFeedbacks = feedbacksCfg.getValueSerializationPair().write(feedbacks);
        String feedbackJson = StandardCharsets.UTF_8.decode(serializedFeedbacks.duplicate()).toString();
        assertTrue(feedbackJson.contains("2026-12-24T17:30:00"), "LocalDateTime debe serializarse en ISO-8601");

        List<FeedbackResponseDto> deserializedFeedbacks = (List<FeedbackResponseDto>) feedbacksCfg.getValueSerializationPair().read(serializedFeedbacks);
        assertNotNull(deserializedFeedbacks);
        assertEquals(1, deserializedFeedbacks.size());
        assertEquals(createdAt, deserializedFeedbacks.get(0).getCreatedAt());

        // 4. Catálogos de roles y privilegios
        RedisCacheConfiguration rolesCfg = configs.get(CacheNames.ROLES_ALL);
        List<RoleResponseDto> roles = List.of(new RoleResponseDto(1L, "ADMIN", "Administrador"));
        List<RoleResponseDto> deserializedRoles = (List<RoleResponseDto>) roundTrip(rolesCfg.getValueSerializationPair(), roles);
        assertEquals("ADMIN", deserializedRoles.get(0).getName());

        RedisCacheConfiguration privsCfg = configs.get(CacheNames.PRIVILEGES_ALL);
        List<PrivilegeResponseDto> privs = List.of(new PrivilegeResponseDto(1L, "READ_FEEDBACK", "Leer"));
        List<PrivilegeResponseDto> deserializedPrivs = (List<PrivilegeResponseDto>) roundTrip(privsCfg.getValueSerializationPair(), privs);
        assertEquals("READ_FEEDBACK", deserializedPrivs.get(0).getName());

        RedisCacheConfiguration rpCfg = configs.get(CacheNames.ROLES_PRIVILEGES);
        RolePrivilegeResponseDto rpDto = new RolePrivilegeResponseDto();
        rpDto.setRolePrivilegeId(5L);
        rpDto.setRoleName("ADMIN");
        rpDto.setPrivilegeName("READ_FEEDBACK");
        List<RolePrivilegeResponseDto> deserializedRp = (List<RolePrivilegeResponseDto>) roundTrip(rpCfg.getValueSerializationPair(), List.of(rpDto));
        assertEquals("READ_FEEDBACK", deserializedRp.get(0).getPrivilegeName());
    }

    private Object roundTrip(RedisSerializationContext.SerializationPair<Object> pair, Object value) {
        ByteBuffer buffer = pair.write(value);
        return pair.read(buffer);
    }
}
